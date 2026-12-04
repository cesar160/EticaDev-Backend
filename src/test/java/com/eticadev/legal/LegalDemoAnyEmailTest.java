package com.eticadev.legal;

import com.eticadev.auth.dto.RegisterLegal;
import com.eticadev.auth.dto.RegisterRequest;
import com.eticadev.integration.PostgresSpringBaseTest;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Con {@code eticadev.demo.restrict-email-domains=false} (perfil academic-demo) se permite
 * registrar cuentas con cualquier correo durante la demostración.
 */
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "eticadev.legal.allow-demo=true",
        "eticadev.demo.restrict-email-domains=false"
})
class LegalDemoAnyEmailTest extends PostgresSpringBaseTest {

    private static final UUID TERMS = UUID.fromString("00000000-0000-4000-8000-000000000080");
    private static final UUID PRIVACY = UUID.fromString("00000000-0000-4000-8000-000000000090");
    private static final String PASSWORD = "DemoPass2026!";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper json;
    @Autowired private JdbcTemplate jdbc;

    @BeforeEach
    void preparar() {
        jdbc.execute("TRUNCATE TABLE solicitudes_arco, eventos_solicitud_arco, registros_idempotencia, "
                + "sesiones_autenticacion, aceptaciones_legales, registros_privacidad, usuarios, "
                + "versiones_documentos_legales RESTART IDENTITY CASCADE");
        insertarDemo(TERMS, "terminos", "Términos de ejemplo [[OPERADOR]]");
        insertarDemo(PRIVACY, "privacidad", "Aviso de ejemplo [[CORREO ARCO REAL]]");
    }

    @Test
    void registroAceptaCorreoCualquieraCuandoLaRestriccionEstaApagada() throws Exception {
        RegisterRequest externo = new RegisterRequest("Persona Real", "persona@gmail.com", 20, PASSWORD,
                new RegisterLegal(TERMS, true, PRIVACY, true, List.of()));
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(externo)))
                .andExpect(status().isCreated());
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM usuarios", Long.class));
    }

    private void insertarDemo(UUID id, String tipo, String texto) {
        String contenido = "> **" + LegalPublicationConfig.AVISO_DEMO + "**\n\n" + texto;
        jdbc.update("INSERT INTO versiones_documentos_legales "
                        + "(id, tipo_documento, version_documento, contenido, hash_contenido, fecha_publicacion, activo) "
                        + "VALUES (?, ?, ?, ?, ?, now(), true)",
                id, tipo, "1.0.0-demo", contenido, LegalDocumentIntegrity.sha256(contenido));
    }
}
