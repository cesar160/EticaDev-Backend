package com.eticadev.db;

import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

@Testcontainers
class EvaluacionIdempotenciaTest extends PostgresBaseTest {

    @Test
    void tokenJtiUnicoYDobleEntregaDeLaMismaSesionFalla() throws SQLException {
        UUID usuario = crearUsuario();
        LeccionFixture leccion = crearLeccion(NIVEL_1, 1);
        UUID variante = crearVarianteLeccion(leccion.id());
        UUID jti = UUID.randomUUID();

        crearSesionEvaluacion(usuario, variante, leccion.id(), null, jti, "prep-" + UUID.randomUUID());
        assertSqlState("23505",
                "INSERT INTO sesiones_evaluacion "
                        + "(id, usuario_id, variante_id, leccion_id, token_jti, estado, fecha_inicio, fecha_expiracion) "
                        + "VALUES (?, ?, ?, ?, ?, 'preparada', now(), now() + interval '30 minutes')",
                UUID.randomUUID(), usuario, variante, leccion.id(), jti);

        UUID sesion = UUID.fromString(queryString(
                "SELECT id FROM sesiones_evaluacion WHERE token_jti = ?", jti));
        crearIntento(sesion, usuario, variante, leccion.id(), null, "key-1", true);

        // Otra clave de idempotencia no permite un segundo intento de la misma sesión.
        assertSqlState("23505",
                "INSERT INTO intentos_evaluacion "
                        + "(id, sesion_evaluacion_id, usuario_id, variante_id, leccion_id, numero_intento, "
                        + " estado, aciertos, total_items, aprobado, energia_descontada, "
                        + " respuestas_usuario, fecha_inicio, idempotency_key) "
                        + "VALUES (?, ?, ?, ?, ?, 2, 'cerrada', 4, 5, true, 0, '{}'::jsonb, now(), ?)",
                UUID.randomUUID(), sesion, usuario, variante, leccion.id(), "key-2");
        assertEquals(1L, countLong("SELECT count(*) FROM intentos_evaluacion WHERE sesion_evaluacion_id = ?", sesion));
    }

    @Test
    void versionVigenteYVersionAprobadaDebenPertenecerASuLeccion() throws SQLException {
        LeccionFixture leccionA = crearLeccion(NIVEL_1, 1);
        LeccionFixture leccionB = crearLeccion(NIVEL_1, 2);

        assertSqlState("23503", "UPDATE lecciones SET version_vigente_id = ? WHERE id = ?",
                leccionB.versionId(), leccionA.id());

        UUID usuario = crearUsuario();
        exec("INSERT INTO progreso_leccion (id, usuario_id, leccion_id) VALUES (?, ?, ?)",
                UUID.randomUUID(), usuario, leccionA.id());
        assertSqlState("23503",
                "UPDATE progreso_leccion SET version_aprobada_id = ? WHERE usuario_id = ? AND leccion_id = ?",
                leccionB.versionId(), usuario, leccionA.id());
    }

    @Test
    void unIntentoNoPuedeUsarVarianteDeOtraLeccionONivel() throws SQLException {
        UUID usuario = crearUsuario();
        LeccionFixture leccionA = crearLeccion(NIVEL_1, 1);
        LeccionFixture leccionB = crearLeccion(NIVEL_1, 2);
        UUID varianteA = crearVarianteLeccion(leccionA.id());
        UUID varianteB = crearVarianteLeccion(leccionB.id());
        UUID jti = UUID.randomUUID();
        UUID sesion = crearSesionEvaluacion(usuario, varianteA, leccionA.id(), null, jti, "prep-" + UUID.randomUUID());

        assertSqlState("23503",
                "INSERT INTO intentos_evaluacion "
                        + "(id, sesion_evaluacion_id, usuario_id, variante_id, leccion_id, numero_intento, "
                        + " estado, aciertos, total_items, aprobado, energia_descontada, "
                        + " respuestas_usuario, fecha_inicio, idempotency_key) "
                        + "VALUES (?, ?, ?, ?, ?, 1, 'cerrada', 4, 5, true, 0, '{}'::jsonb, now(), ?)",
                UUID.randomUUID(), sesion, usuario, varianteB, leccionA.id(), "clave-cruzada");

        UUID varianteDesafio = crearVarianteDesafio(NIVEL_2);
        assertSqlState("23514",
                "INSERT INTO sesiones_evaluacion "
                        + "(id, usuario_id, variante_id, leccion_id, token_jti, estado, fecha_inicio, fecha_expiracion) "
                        + "VALUES (?, ?, ?, ?, ?, 'preparada', now(), now() + interval '30 minutes')",
                UUID.randomUUID(), usuario, varianteDesafio, leccionA.id(), UUID.randomUUID());
    }

    @Test
    void idempotenciaRechazaCargaDistintaParaLaMismaClave() throws SQLException {
        UUID usuario = crearUsuario();
        String clave = "clave-" + UUID.randomUUID();
        String huellaA = "a".repeat(64);
        String huellaB = "b".repeat(64);

        exec("INSERT INTO registros_idempotencia "
                        + "(id, usuario_id, operacion, clave, huella_solicitud, estado, codigo_http, "
                        + " resultado_publico, fecha_expiracion) "
                        + "VALUES (?, ?, 'games_action', ?, ?, 'completada', 200, '{\"ok\":true}'::jsonb, "
                        + "now() + interval '1 day')",
                UUID.randomUUID(), usuario, clave, huellaA);

        // Misma clave con otra carga (huella distinta) es conflicting key: el backend responde 409.
        assertSqlState("23505",
                "INSERT INTO registros_idempotencia "
                        + "(id, usuario_id, operacion, clave, huella_solicitud, estado, fecha_expiracion) "
                        + "VALUES (?, ?, 'games_action', ?, ?, 'en_proceso', now() + interval '1 day')",
                UUID.randomUUID(), usuario, clave, huellaB);

        assertSqlState("23514",
                "INSERT INTO registros_idempotencia "
                        + "(id, usuario_id, operacion, clave, huella_solicitud, fecha_expiracion) "
                        + "VALUES (?, ?, 'games_action', ?, 'contrasena-en-claro', now() + interval '1 day')",
                UUID.randomUUID(), usuario, "clave-" + UUID.randomUUID());
    }

    @Test
    void unUsuarioNoPuedeApropiarseDeIntentosOXpDeOtro() throws SQLException {
        UUID usuarioA = crearUsuario();
        UUID usuarioB = crearUsuario();
        LeccionFixture leccion = crearLeccion(NIVEL_1, 1);
        UUID variante = crearVarianteLeccion(leccion.id());
        UUID sesion = crearSesionEvaluacion(usuarioA, variante, leccion.id(), null,
                UUID.randomUUID(), "prep-" + UUID.randomUUID());
        UUID intentoA = crearIntento(sesion, usuarioA, variante, leccion.id(), null, "intento-a", true);

        assertSqlState("23503",
                "INSERT INTO eventos_xp (id, usuario_id, tipo_recompensa, clave_origen, cantidad, "
                        + "referencia_intento_id) VALUES (?, ?, 'leccion', ?, 100, ?)",
                UUID.randomUUID(), usuarioB, "lesson:" + leccion.id(), intentoA);
        assertEquals(0L, countLong("SELECT count(*) FROM eventos_xp WHERE usuario_id = ?", usuarioB));
    }

    @Test
    void eventosXpSonUnicosYNoSuperanElMaximoTeoricoDe2700() throws SQLException {
        UUID usuario = crearUsuario();
        List<UUID> lecciones = new ArrayList<>();

        for (int orden = 1; orden <= 4; orden++) {
            UUID nivel = UUID.fromString(String.format("00000000-0000-4000-8000-%012d", orden));
            for (int posicion = 1; posicion <= 4; posicion++) {
                lecciones.add(crearLeccion(nivel, posicion).id());
            }
        }
        assertEquals(16, lecciones.size());

        for (UUID leccion : lecciones) {
            exec("INSERT INTO eventos_xp (id, usuario_id, tipo_recompensa, clave_origen, cantidad) "
                            + "VALUES (?, ?, 'leccion', ?, 100)",
                    UUID.randomUUID(), usuario, "lesson:" + leccion);
        }
        for (UUID nivel : List.of(NIVEL_1, NIVEL_2, NIVEL_3, NIVEL_4)) {
            exec("INSERT INTO eventos_xp (id, usuario_id, tipo_recompensa, clave_origen, cantidad) "
                            + "VALUES (?, ?, 'desafio_nivel', ?, 200)",
                    UUID.randomUUID(), usuario, "level:" + nivel);
        }
        for (String juego : List.of("quiz", "ahorcado", "sopa_letras")) {
            exec("INSERT INTO eventos_xp (id, usuario_id, tipo_recompensa, clave_origen, cantidad) "
                            + "VALUES (?, ?, 'repaso', ?, 20)",
                    UUID.randomUUID(), usuario, "review:" + juego + ":GENERAL");
            for (UUID nivel : List.of(NIVEL_1, NIVEL_2, NIVEL_3, NIVEL_4)) {
                exec("INSERT INTO eventos_xp (id, usuario_id, tipo_recompensa, clave_origen, cantidad) "
                                + "VALUES (?, ?, 'repaso', ?, 20)",
                        UUID.randomUUID(), usuario, "review:" + juego + ":LEVEL:" + nivel);
            }
        }

        assertEquals(35L, countLong("SELECT count(*) FROM eventos_xp WHERE usuario_id = ?", usuario));
        assertEquals(2700L, countLong("SELECT coalesce(sum(cantidad), 0) FROM eventos_xp WHERE usuario_id = ?", usuario));

        assertSqlState("23505",
                "INSERT INTO eventos_xp (id, usuario_id, tipo_recompensa, clave_origen, cantidad) "
                        + "VALUES (?, ?, 'leccion', ?, 100)",
                UUID.randomUUID(), usuario, "lesson:" + lecciones.get(0));

        assertSqlState("23503",
                "INSERT INTO eventos_xp (id, usuario_id, tipo_recompensa, clave_origen, cantidad) "
                        + "VALUES (?, ?, 'leccion', ?, 100)",
                UUID.randomUUID(), usuario, "lesson:" + UUID.randomUUID());

        assertSqlState("23514",
                "INSERT INTO eventos_xp (id, usuario_id, tipo_recompensa, clave_origen, cantidad) "
                        + "VALUES (?, ?, 'leccion', ?, 200)",
                UUID.randomUUID(), usuario, "lesson:" + lecciones.get(1));
    }
}
