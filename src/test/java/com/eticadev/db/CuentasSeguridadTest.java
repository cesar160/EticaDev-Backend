package com.eticadev.db;

import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.SQLException;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

@Testcontainers
class CuentasSeguridadTest extends PostgresBaseTest {

    @Test
    void correoNormalizadoDuplicadoFalla() throws SQLException {
        UUID usuario = crearUsuario();
        String correo = queryString("SELECT correo_normalizado FROM usuarios WHERE id = ?", usuario);

        assertSqlState("23505",
                "INSERT INTO usuarios (id, nombre, correo_normalizado, correo_original, edad_declarada, password_hash) "
                        + "VALUES (?, 'Otro usuario', ?, ?, 20, 'hash-fixture')",
                UUID.randomUUID(), correo, correo.toUpperCase());

        assertEquals(1L, countLong("SELECT count(*) FROM usuarios"));
    }

    @Test
    void edadMenorA18FallaY18EsAceptada() throws SQLException {
        assertSqlState("23514",
                "INSERT INTO usuarios (id, nombre, correo_normalizado, correo_original, edad_declarada, password_hash) "
                        + "VALUES (?, 'Menor', ?, ?, 17, 'hash-fixture')",
                UUID.randomUUID(), "menor-" + UUID.randomUUID() + "@ejemplo.invalid", "menor@ejemplo.invalid");

        crearUsuario();
        assertEquals(1L, countLong("SELECT count(*) FROM usuarios WHERE edad_declarada = 20"));
    }

    @Test
    void soloExistePasswordHashYNingunSecretoEnClaro() throws SQLException {
        assertEquals(0L, countLong("SELECT count(*) FROM information_schema.columns "
                + "WHERE table_schema = 'public' AND table_name = 'usuarios' "
                + "AND column_name IN ('password', 'contrasena', 'clave', 'refresh_token', 'api_key', 'groq_key')"));
        assertEquals(1L, countLong("SELECT count(*) FROM information_schema.columns "
                + "WHERE table_schema = 'public' AND table_name = 'usuarios' AND column_name = 'password_hash'"));
        assertEquals(1L, countLong("SELECT count(*) FROM information_schema.columns "
                + "WHERE table_schema = 'public' AND table_name = 'sesiones_autenticacion' "
                + "AND column_name = 'refresh_token_hash'"));
        assertEquals(0L, countLong("SELECT count(*) FROM information_schema.columns "
                + "WHERE table_schema = 'public' AND table_name = 'sesiones_autenticacion' "
                + "AND column_name = 'refresh_token'"));
    }

    @Test
    void aceptacionesYRegistrosPrivacidadUsanElTipoDeDocumentoCorrecto() throws SQLException {
        UUID usuario = crearUsuario();
        UUID terminos = crearDocumentoLegal("terminos");
        UUID privacidad = crearDocumentoLegal("privacidad");

        assertSqlState("23514",
                "INSERT INTO aceptaciones_legales (id, usuario_id, documento_version_id, metodo_aceptacion) "
                        + "VALUES (?, ?, ?, 'checkbox-fixture')",
                UUID.randomUUID(), usuario, privacidad);

        exec("INSERT INTO aceptaciones_legales (id, usuario_id, documento_version_id, metodo_aceptacion) "
                        + "VALUES (?, ?, ?, 'checkbox-fixture')",
                UUID.randomUUID(), usuario, terminos);

        assertSqlState("23514",
                "INSERT INTO registros_privacidad (id, usuario_id, documento_version_id, tipo_evento) "
                        + "VALUES (?, ?, ?, 'aviso_presentado')",
                UUID.randomUUID(), usuario, terminos);

        exec("INSERT INTO registros_privacidad (id, usuario_id, documento_version_id, tipo_evento) "
                        + "VALUES (?, ?, ?, 'aviso_presentado')",
                UUID.randomUUID(), usuario, privacidad);

        assertSqlState("23505",
                "INSERT INTO versiones_documentos_legales "
                        + "(id, tipo_documento, version_documento, contenido, hash_contenido, fecha_publicacion, activo) "
                        + "VALUES (?, 'terminos', 'v2-fixture', 'otro texto ficticio', ?, now(), true)",
                UUID.randomUUID(), "1".repeat(64));
    }

    @Test
    void revocarConsentimientoExigeOtorgamientoPrevio() throws SQLException {
        UUID usuario = crearUsuario();
        UUID privacidad = crearDocumentoLegal("privacidad");
        String finalidad = "finalidad-ficticia";

        assertSqlState("23514",
                "INSERT INTO registros_privacidad "
                        + "(id, usuario_id, documento_version_id, finalidad, tipo_evento, clave_idempotencia) "
                        + "VALUES (?, ?, ?, ?, 'consentimiento_revocado', ?)",
                UUID.randomUUID(), usuario, privacidad, finalidad, "revocacion-" + UUID.randomUUID());

        exec("INSERT INTO registros_privacidad "
                        + "(id, usuario_id, documento_version_id, finalidad, tipo_evento, clave_idempotencia) "
                        + "VALUES (?, ?, ?, ?, 'consentimiento_otorgado', ?)",
                UUID.randomUUID(), usuario, privacidad, finalidad, "otorgamiento-" + UUID.randomUUID());
        exec("INSERT INTO registros_privacidad "
                        + "(id, usuario_id, documento_version_id, finalidad, tipo_evento, clave_idempotencia) "
                        + "VALUES (?, ?, ?, ?, 'consentimiento_revocado', ?)",
                UUID.randomUUID(), usuario, privacidad, finalidad, "revocacion-" + UUID.randomUUID());

        assertEquals(2L, countLong("SELECT count(*) FROM registros_privacidad WHERE usuario_id = ?", usuario));
    }

    @Test
    void sesionesAutenticacionGuardanSoloHashYRespetanVigencia() throws SQLException {
        UUID usuario = crearUsuario();
        UUID familia = UUID.randomUUID();
        String hash = UUID.randomUUID().toString().repeat(2);

        exec("INSERT INTO sesiones_autenticacion "
                        + "(id, usuario_id, familia_id, refresh_token_hash, plataforma, "
                        + " fecha_expiracion, fecha_expiracion_familia) "
                        + "VALUES (?, ?, ?, ?, 'android', now() + interval '15 minutes', now() + interval '7 days')",
                UUID.randomUUID(), usuario, familia, hash);

        assertSqlState("23505",
                "INSERT INTO sesiones_autenticacion "
                        + "(id, usuario_id, familia_id, refresh_token_hash, plataforma, "
                        + " fecha_expiracion, fecha_expiracion_familia) "
                        + "VALUES (?, ?, ?, ?, 'web', now() + interval '15 minutes', now() + interval '7 days')",
                UUID.randomUUID(), usuario, familia, hash);

        assertSqlState("23514",
                "INSERT INTO sesiones_autenticacion "
                        + "(id, usuario_id, familia_id, refresh_token_hash, plataforma, "
                        + " fecha_expiracion, fecha_expiracion_familia) "
                        + "VALUES (?, ?, ?, ?, 'ios', now() + interval '15 minutes', now() + interval '7 days')",
                UUID.randomUUID(), usuario, familia, UUID.randomUUID().toString().repeat(2));

        assertSqlState("23514",
                "INSERT INTO sesiones_autenticacion "
                        + "(id, usuario_id, familia_id, refresh_token_hash, plataforma, "
                        + " fecha_expiracion, fecha_expiracion_familia) "
                        + "VALUES (?, ?, ?, ?, 'web', now() + interval '8 days', now() + interval '7 days')",
                UUID.randomUUID(), usuario, familia, UUID.randomUUID().toString().repeat(2));
    }
}
