package com.eticadev.db;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Testcontainers
class MigracionesV6Test extends PostgresBaseTest {

    @Test
    void aplicaNueveMigracionesYReiniciarNoLasRepite() throws SQLException {
        assertEquals(9L, countLong("SELECT count(*) FROM flyway_schema_history WHERE success = true"));

        Flyway.configure()
                .dataSource(jdbcUrl, POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration")
                .load()
                .migrate();

        assertEquals(9L, countLong("SELECT count(*) FROM flyway_schema_history WHERE success = true"));
        assertEquals("9", queryString(
                "SELECT version FROM flyway_schema_history WHERE success = true ORDER BY installed_rank DESC LIMIT 1"));
    }

    @Test
    void existenExactamenteLas22TablasDeNegocioDelDbmlV6() throws SQLException {
        Set<String> esperadas = Set.of(
                "usuarios", "sesiones_autenticacion", "versiones_documentos_legales",
                "aceptaciones_legales", "registros_privacidad", "solicitudes_arco",
                "eventos_solicitud_arco", "niveles", "lecciones", "versiones_leccion",
                "variantes_actividad", "variantes_fuentes", "progreso_leccion", "progreso_nivel",
                "sesiones_evaluacion", "registros_idempotencia", "intentos_evaluacion",
                "sesiones_repaso", "estado_energia", "eventos_xp", "insignias", "insignias_usuario");

        Set<String> reales = new HashSet<>();
        try (Connection c = connection(); Statement st = c.createStatement();
             ResultSet rs = st.executeQuery(
                     "SELECT table_name FROM information_schema.tables "
                             + "WHERE table_schema = 'public' AND table_type = 'BASE TABLE' "
                             + "AND table_name <> 'flyway_schema_history'")) {
            while (rs.next()) {
                reales.add(rs.getString(1));
            }
        }
        assertEquals(esperadas, reales, "Debe haber exactamente 22 tablas de negocio del DBML v6");
    }

    @Test
    void estanPresentesForeignKeysChecksEIndicesParciales() throws SQLException {
        assertTrue(countLong("SELECT count(*) FROM information_schema.table_constraints "
                + "WHERE constraint_schema = 'public' AND constraint_type = 'FOREIGN KEY'") >= 30,
                "Faltan foreign keys, incluidas las compuestas de V6");
        assertTrue(countLong("SELECT count(*) FROM information_schema.table_constraints "
                + "WHERE constraint_schema = 'public' AND constraint_type = 'CHECK'") >= 30,
                "Faltan checks de integridad");
        assertTrue(countLong("SELECT count(*) FROM pg_indexes "
                + "WHERE schemaname = 'public' AND indexdef LIKE '%WHERE%'") >= 4,
                "Faltan índices parciales para filas vigentes");
        assertEquals(2L, countLong("SELECT count(*) FROM pg_proc "
                + "WHERE proname IN ('recargar_energia', 'suprimir_cuenta_usuario')"));
        assertEquals(1L, countLong("SELECT count(*) FROM pg_trigger "
                + "WHERE tgrelid = 'eventos_xp'::regclass AND NOT tgisinternal"));
    }

    @Test
    void catalogoOficialSinUsuariosNiTextosLegales() throws SQLException {
        assertEquals(4L, countLong("SELECT count(*) FROM niveles"));
        assertEquals(16L, countLong("SELECT count(*) FROM lecciones"));
        assertEquals(16L, countLong("SELECT count(*) FROM versiones_leccion"));
        assertEquals(4L, countLong("SELECT count(*) FROM variantes_actividad "
                + "WHERE contexto_tipo = 'desafio_nivel' AND contenido->>'origen' = 'catalogo_oficial'"));
        assertEquals(10L, countLong("SELECT count(*) FROM insignias"));
        assertEquals(0L, countLong("SELECT count(*) FROM versiones_documentos_legales"),
                "No se inventan textos legales");
        assertEquals(0L, countLong("SELECT count(*) FROM usuarios"), "No se siembran usuarios reales");
        assertEquals("BDG_01", queryString("SELECT id FROM insignias ORDER BY orden_visual LIMIT 1"));
        assertEquals("Maestría ÉticaDev", queryString(
                "SELECT nombre FROM insignias ORDER BY orden_visual DESC LIMIT 1"));
        assertEquals("Fundamentos Éticos", queryString("SELECT titulo FROM niveles WHERE orden = 1"));
    }
}
