package com.eticadev.db;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Infraestructura común: PostgreSQL 16 REAL (Testcontainers) + Flyway sobre el CLASSPATH de producción.
 * Las credenciales del contenedor son efímeras, generadas por Testcontainers; no son credenciales reales.
 */
@Testcontainers
public abstract class PostgresBaseTest {

    protected static final UUID NIVEL_1 = UUID.fromString("00000000-0000-4000-8000-000000000001");
    protected static final UUID NIVEL_2 = UUID.fromString("00000000-0000-4000-8000-000000000002");
    protected static final UUID NIVEL_3 = UUID.fromString("00000000-0000-4000-8000-000000000003");
    protected static final UUID NIVEL_4 = UUID.fromString("00000000-0000-4000-8000-000000000004");

    @Container
    protected static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16")
            .withDatabaseName("eticadev_test");

    protected static String jdbcUrl;

    @BeforeAll
    static void migrarBase() {
        jdbcUrl = POSTGRES.getJdbcUrl();
        Flyway.configure()
                .dataSource(jdbcUrl, POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration")
                .load()
                .migrate();
    }

    /**
     * Testcontainers 2.x mantiene el contenedor entre clases de prueba: cada método
     * parte de una base limpia y vuelve a sembrar sólo los catálogos de V7.
     */
    @BeforeEach
    void reiniciarDatosDePrueba() throws Exception {
        try (Connection c = connection(); Statement st = c.createStatement()) {
            st.execute("TRUNCATE TABLE "
                    + "aceptaciones_legales, registros_privacidad, sesiones_autenticacion, "
                    + "solicitudes_arco, eventos_solicitud_arco, variantes_fuentes, "
                    + "intentos_evaluacion, sesiones_evaluacion, registros_idempotencia, "
                    + "sesiones_repaso, progreso_leccion, progreso_nivel, estado_energia, "
                    + "eventos_xp, insignias_usuario, versiones_leccion, lecciones, niveles, "
                    + "variantes_actividad, insignias, versiones_documentos_legales, usuarios "
                    + "RESTART IDENTITY CASCADE");
        }
        volverASembrarCatalogos();
    }

    private static void volverASembrarCatalogos() throws Exception {
        String sql;
        try (InputStream in = PostgresBaseTest.class.getClassLoader()
                .getResourceAsStream("db/migration/V7__catalogos_base.sql")) {
            if (in == null) {
                throw new IllegalStateException("No se encontró db/migration/V7__catalogos_base.sql");
            }
            sql = new String(in.readAllBytes(), StandardCharsets.UTF_8).lines()
                    .filter(linea -> !linea.trim().startsWith("--"))
                    .collect(Collectors.joining("\n"));
        }
        for (String sentencia : sql.split(";")) {
            if (!sentencia.isBlank()) {
                exec(sentencia);
            }
        }
        // V8 carga el catálogo educativo oficial; la función existe en la migración aplicada.
        ejecutarFuncion("SELECT cargar_catalogo_educativo_oficial()");
    }

    protected static Connection connection() throws SQLException {
        return DriverManager.getConnection(jdbcUrl, POSTGRES.getUsername(), POSTGRES.getPassword());
    }

    protected static void exec(String sql, Object... params) throws SQLException {
        try (Connection c = connection(); PreparedStatement ps = c.prepareStatement(sql)) {
            bind(ps, params);
            ps.executeUpdate();
        }
    }

    protected static void ejecutarFuncion(String sql, Object... params) throws SQLException {
        try (Connection c = connection(); PreparedStatement ps = c.prepareStatement(sql)) {
            bind(ps, params);
            ps.execute();
        }
    }

    protected static long countLong(String sql, Object... params) throws SQLException {
        try (Connection c = connection(); PreparedStatement ps = c.prepareStatement(sql)) {
            bind(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next(), "La consulta debía devolver una fila: " + sql);
                return rs.getLong(1);
            }
        }
    }

    protected static String queryString(String sql, Object... params) throws SQLException {
        try (Connection c = connection(); PreparedStatement ps = c.prepareStatement(sql)) {
            bind(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next(), "La consulta debía devolver una fila: " + sql);
                return rs.getString(1);
            }
        }
    }

    protected static void assertSqlState(String sqlState, String sql, Object... params) throws SQLException {
        SQLException error = assertThrows(SQLException.class, () -> exec(sql, params));
        assertTrue(error.getSQLState() != null && error.getSQLState().startsWith(sqlState),
                () -> "Se esperaba SQLState " + sqlState + " pero fue " + error.getSQLState() + ": " + error.getMessage());
    }

    private static void bind(PreparedStatement ps, Object... params) throws SQLException {
        for (int i = 0; i < params.length; i++) {
            ps.setObject(i + 1, params[i]);
        }
    }

    // ---------- Fixtures ficticios (sin datos personales reales ni secretos) ----------

    protected static UUID crearUsuario() throws SQLException {
        UUID id = UUID.randomUUID();
        exec("INSERT INTO usuarios (id, nombre, correo_normalizado, correo_original, edad_declarada, password_hash) "
                        + "VALUES (?, 'Usuario Ficticio', ?, ?, 20, 'argon2id-hash-fixture')",
                id, "usuario-" + id + "@ejemplo.invalid", "Usuario-" + id + "@Ejemplo.invalid");
        exec("INSERT INTO estado_energia (usuario_id) VALUES (?)", id);
        return id;
    }

    protected static UUID crearDocumentoLegal(String tipo) throws SQLException {
        UUID id = UUID.randomUUID();
        exec("INSERT INTO versiones_documentos_legales "
                        + "(id, tipo_documento, version_documento, contenido, hash_contenido, fecha_publicacion, activo) "
                        + "VALUES (?, ?, 'v1-fixture', 'texto legal ficticio de prueba', ?, now(), true)",
                id, tipo, "0".repeat(64));
        return id;
    }

    protected record LeccionFixture(UUID id, UUID versionId) { }

    protected static LeccionFixture crearLeccion(UUID nivelId, int posicion) throws SQLException {
        // El catálogo oficial ocupa las 4 posiciones de cada nivel: se libera esa
        // ranura únicamente en la base efímera de pruebas (nunca en producción).
        exec("UPDATE lecciones SET version_vigente_id = NULL WHERE nivel_id = ? AND posicion = ?",
                nivelId, posicion);
        exec("DELETE FROM variantes_fuentes WHERE version_leccion_id IN ("
                + "SELECT id FROM versiones_leccion WHERE leccion_id IN ("
                + "SELECT id FROM lecciones WHERE nivel_id = ? AND posicion = ?))", nivelId, posicion);
        exec("DELETE FROM versiones_leccion WHERE leccion_id IN ("
                + "SELECT id FROM lecciones WHERE nivel_id = ? AND posicion = ?)", nivelId, posicion);
        exec("DELETE FROM lecciones WHERE nivel_id = ? AND posicion = ?", nivelId, posicion);

        UUID id = UUID.randomUUID();
        exec("INSERT INTO lecciones (id, nivel_id, posicion, titulo, tipo_actividad_final) "
                        + "VALUES (?, ?, ?, 'Lección ficticia de prueba', 'quiz')", id, nivelId, posicion);
        UUID versionId = UUID.randomUUID();
        exec("INSERT INTO versiones_leccion "
                        + "(id, leccion_id, numero_version, concepto, ejemplo, puntos_clave, fecha_publicacion) "
                        + "VALUES (?, ?, 1, '{}'::jsonb, '{}'::jsonb, '[]'::jsonb, now())", versionId, id);
        exec("UPDATE lecciones SET version_vigente_id = ? WHERE id = ?", versionId, id);
        return new LeccionFixture(id, versionId);
    }

    protected static UUID crearVarianteLeccion(UUID leccionId) throws SQLException {
        UUID id = UUID.randomUUID();
        exec("INSERT INTO variantes_actividad "
                        + "(id, contexto_tipo, leccion_id, tipo_juego, contenido, claves_respuesta, "
                        + " version_esquema, validada, fecha_validacion) "
                        + "VALUES (?, 'leccion', ?, 'quiz', '{}'::jsonb, '{}'::jsonb, 1, true, now())",
                id, leccionId);
        UUID versionId = UUID.fromString(queryString(
                "SELECT version_vigente_id FROM lecciones WHERE id = ?", leccionId));
        exec("INSERT INTO variantes_fuentes (variante_id, version_leccion_id) VALUES (?, ?)", id, versionId);
        return id;
    }

    protected static UUID crearVarianteDesafio(UUID nivelId) throws SQLException {
        UUID id = UUID.randomUUID();
        exec("INSERT INTO variantes_actividad "
                        + "(id, contexto_tipo, nivel_id, tipo_juego, contenido, claves_respuesta, "
                        + " version_esquema, validada, fecha_validacion) "
                        + "VALUES (?, 'desafio_nivel', ?, 'quiz', '{}'::jsonb, '{}'::jsonb, 1, true, now())",
                id, nivelId);
        return id;
    }

    protected static UUID crearVarianteRepaso(String tipoJuego) throws SQLException {
        UUID id = UUID.randomUUID();
        exec("INSERT INTO variantes_actividad "
                        + "(id, contexto_tipo, tipo_juego, contenido, claves_respuesta, "
                        + " version_esquema, validada, fecha_validacion) "
                        + "VALUES (?, 'repaso', ?, '{}'::jsonb, '{}'::jsonb, 1, true, now())",
                id, tipoJuego);
        return id;
    }

    protected static UUID crearSesionEvaluacion(UUID usuarioId, UUID varianteId, UUID leccionId,
                                                UUID nivelId, UUID jti, String clavePreparacion)
            throws SQLException {
        UUID id = UUID.randomUUID();
        exec("INSERT INTO sesiones_evaluacion "
                        + "(id, usuario_id, variante_id, leccion_id, nivel_id, token_jti, estado, "
                        + " fecha_inicio, fecha_expiracion, clave_preparacion) "
                        + "VALUES (?, ?, ?, ?, ?, ?, 'preparada', now(), now() + interval '30 minutes', ?)",
                id, usuarioId, varianteId, leccionId, nivelId, jti, clavePreparacion);
        return id;
    }

    protected static UUID crearIntento(UUID sesionId, UUID usuarioId, UUID varianteId,
                                       UUID leccionId, UUID nivelId, String clave, boolean aprobado)
            throws SQLException {
        UUID id = UUID.randomUUID();
        exec("INSERT INTO intentos_evaluacion "
                        + "(id, sesion_evaluacion_id, usuario_id, variante_id, leccion_id, nivel_id, "
                        + " numero_intento, estado, aciertos, total_items, aprobado, energia_descontada, "
                        + " respuestas_usuario, fecha_inicio, idempotency_key) "
                        + "VALUES (?, ?, ?, ?, ?, ?, 1, 'cerrada', ?, 5, ?, 0, '{}'::jsonb, now(), ?)",
                id, sesionId, usuarioId, varianteId, leccionId, nivelId,
                aprobado ? 4 : 2, aprobado, clave);
        return id;
    }

    protected static UUID crearSesionRepaso(UUID usuarioId, UUID varianteId, String tipoJuego,
                                            String modo, UUID nivelId) throws SQLException {
        UUID id = UUID.randomUUID();
        exec("INSERT INTO sesiones_repaso "
                        + "(id, usuario_id, variante_id, tipo_juego, modo, nivel_id, estado, "
                        + " fecha_expiracion, estado_juego) "
                        + "VALUES (?, ?, ?, ?, ?, ?, 'activa', now() + interval '30 minutes', "
                        + "'{\"letras\":[],\"errores\":0}'::jsonb)",
                id, usuarioId, varianteId, tipoJuego, modo, nivelId);
        return id;
    }

    protected static void assertTablaVacia(String tabla, String columna, UUID usuarioId) throws SQLException {
        assertEquals(0L, countLong("SELECT count(*) FROM " + tabla + " WHERE " + columna + " = ?", usuarioId),
                "No debían quedar filas de " + tabla + " para el usuario suprimido");
    }

    protected static void usarConexion(SqlConsumer consumer) throws SQLException {
        try (Connection c = connection(); Statement st = c.createStatement()) {
            consumer.accept(st);
        }
    }

    @FunctionalInterface
    protected interface SqlConsumer {
        void accept(Statement statement) throws SQLException;
    }
}
