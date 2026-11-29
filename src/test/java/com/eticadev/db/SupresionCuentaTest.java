package com.eticadev.db;

import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.SQLException;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Testcontainers
class SupresionCuentaTest extends PostgresBaseTest {

    @Test
    void suprimirCuentaBorraDatosPersonalesConservaCatalogosYDesvinculaArco() throws SQLException {
        UUID usuario = crearUsuario();
        UUID terminos = crearDocumentoLegal("terminos");
        UUID privacidad = crearDocumentoLegal("privacidad");
        LeccionFixture leccion = crearLeccion(NIVEL_1, 1);
        UUID variante = crearVarianteLeccion(leccion.id());
        UUID varianteRepaso = crearVarianteRepaso("quiz");

        exec("INSERT INTO aceptaciones_legales (id, usuario_id, documento_version_id, metodo_aceptacion) "
                        + "VALUES (?, ?, ?, 'checkbox-fixture')",
                UUID.randomUUID(), usuario, terminos);
        exec("INSERT INTO registros_privacidad (id, usuario_id, documento_version_id, tipo_evento) "
                        + "VALUES (?, ?, ?, 'aviso_presentado')",
                UUID.randomUUID(), usuario, privacidad);
        exec("INSERT INTO sesiones_autenticacion "
                        + "(id, usuario_id, familia_id, refresh_token_hash, plataforma, "
                        + " fecha_expiracion, fecha_expiracion_familia) "
                        + "VALUES (?, ?, ?, ?, 'web', now() + interval '15 minutes', now() + interval '7 days')",
                UUID.randomUUID(), usuario, UUID.randomUUID(), UUID.randomUUID().toString().repeat(2));
        exec("INSERT INTO progreso_leccion (id, usuario_id, leccion_id, version_aprobada_id) "
                        + "VALUES (?, ?, ?, ?)",
                UUID.randomUUID(), usuario, leccion.id(), leccion.versionId());
        exec("INSERT INTO progreso_nivel (id, usuario_id, nivel_id) VALUES (?, ?, ?)",
                UUID.randomUUID(), usuario, NIVEL_1);
        exec("INSERT INTO insignias_usuario (id, usuario_id, insignia_id) VALUES (?, ?, 'BDG_01')",
                UUID.randomUUID(), usuario);
        exec("INSERT INTO registros_idempotencia "
                        + "(id, usuario_id, operacion, clave, huella_solicitud, fecha_expiracion) "
                        + "VALUES (?, ?, 'games_action', ?, ?, now() + interval '1 day')",
                UUID.randomUUID(), usuario, "clave-" + UUID.randomUUID(), "c".repeat(64));

        UUID sesion = crearSesionEvaluacion(usuario, variante, leccion.id(), null,
                UUID.randomUUID(), "prep-" + UUID.randomUUID());
        UUID intento = crearIntento(sesion, usuario, variante, leccion.id(), null, "clave-intento", true);
        UUID sesionRepaso = crearSesionRepaso(usuario, varianteRepaso, "quiz", "general", null);

        exec("INSERT INTO eventos_xp (id, usuario_id, tipo_recompensa, clave_origen, cantidad, "
                        + "referencia_intento_id) VALUES (?, ?, 'leccion', ?, 100, ?)",
                UUID.randomUUID(), usuario, "lesson:" + leccion.id(), intento);
        exec("INSERT INTO eventos_xp (id, usuario_id, tipo_recompensa, clave_origen, cantidad, "
                        + "referencia_sesion_id) VALUES (?, ?, 'repaso', ?, 20, ?)",
                UUID.randomUUID(), usuario, "review:quiz:GENERAL", sesionRepaso);

        UUID solicitud = UUID.randomUUID();
        exec("INSERT INTO solicitudes_arco "
                        + "(id, folio, usuario_id, tipo_derecho, canal, origen_solicitud, fecha_limite_respuesta) "
                        + "VALUES (?, ?, ?, 'cancelacion', 'app', 'eliminar_cuenta_perfil', now() + interval '2 days')",
                solicitud, UUID.randomUUID(), usuario);
        exec("INSERT INTO eventos_solicitud_arco (id, solicitud_id, tipo_evento, actor_tipo) "
                        + "VALUES (?, ?, 'recibida', 'usuario')",
                UUID.randomUUID(), solicitud);

        try (var c = connection(); var ps = c.prepareStatement("SELECT suprimir_cuenta_usuario(?)")) {
            ps.setObject(1, usuario);
            ps.execute();
        }

        assertEquals(0L, countLong("SELECT count(*) FROM usuarios WHERE id = ?", usuario));
        assertTablaVacia("aceptaciones_legales", "usuario_id", usuario);
        assertTablaVacia("registros_privacidad", "usuario_id", usuario);
        assertTablaVacia("sesiones_autenticacion", "usuario_id", usuario);
        assertTablaVacia("progreso_leccion", "usuario_id", usuario);
        assertTablaVacia("progreso_nivel", "usuario_id", usuario);
        assertTablaVacia("insignias_usuario", "usuario_id", usuario);
        assertTablaVacia("registros_idempotencia", "usuario_id", usuario);
        assertTablaVacia("sesiones_evaluacion", "usuario_id", usuario);
        assertTablaVacia("intentos_evaluacion", "usuario_id", usuario);
        assertTablaVacia("sesiones_repaso", "usuario_id", usuario);
        assertTablaVacia("eventos_xp", "usuario_id", usuario);
        assertTablaVacia("estado_energia", "usuario_id", usuario);

        assertEquals(1L, countLong("SELECT count(*) FROM solicitudes_arco WHERE id = ? AND usuario_id IS NULL", solicitud));
        assertTrue(countLong("SELECT count(*) FROM solicitudes_arco WHERE id = ? AND fecha_supresion_bd IS NOT NULL",
                solicitud) == 1, "La constancia ARCO conserva la fecha de supresión");
        assertEquals(1L, countLong("SELECT count(*) FROM eventos_solicitud_arco WHERE solicitud_id = ?", solicitud));
        assertEquals(4L, countLong("SELECT count(*) FROM niveles"));
        assertEquals(10L, countLong("SELECT count(*) FROM insignias"));
        assertEquals(2L, countLong("SELECT count(*) FROM versiones_documentos_legales"));
    }
}
