package com.eticadev.legal;

import com.eticadev.auth.dto.LoginRequest;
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
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Demostración académica: documentos DEMO con aviso visible, cuentas ficticias y flujo ARCO
 * funcional. Nunca se habilita en producción (ver LegalPublicationConfig).
 */
@AutoConfigureMockMvc
@TestPropertySource(properties = "eticadev.legal.allow-demo=true")
class LegalDemoIntegrationTest extends PostgresSpringBaseTest {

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
    void documentoDemoSeEntregaConAvisoAcademicoVisible() throws Exception {
        mockMvc.perform(get("/api/v1/legal/documents/current").param("type", "TERMS"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value("1.0.0-demo"))
                .andExpect(jsonPath("$.estado").value("DEMO"))
                .andExpect(jsonPath("$.avisoAcademico").value(
                        org.hamcrest.Matchers.containsString("DEMOSTRACIÓN ACADÉMICA")))
                .andExpect(jsonPath("$.content").value(
                        org.hamcrest.Matchers.containsString("NO está aprobado para publicación")));
    }

    @Test
    void registroConCuentaFicticiaYFlujoArcoFuncionanEnDemo() throws Exception {
        String correo = "demo-" + UUID.randomUUID() + "@ejemplo.com";
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(registro(correo))))
                .andExpect(status().isCreated());

        assertEquals(1, cuenta("aceptaciones_legales"));
        assertEquals(2, cuenta("registros_privacidad"));

        String token = json.readTree(mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(new LoginRequest(correo, PASSWORD))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).get("accessToken").asText();

        String cuerpo = mockMvc.perform(post("/api/v1/arco/requests")
                        .header("Authorization", "Bearer " + token)
                        .header("Idempotency-Key", "demo-arco-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"right\":\"ACCESS\",\"reasonCode\":\"CONSULTA_DATOS\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("RECEIVED"))
                .andExpect(jsonPath("$.responseDueAt").exists())
                .andReturn().getResponse().getContentAsString();
        String folio = json.readTree(cuerpo).get("folio").asText();
        assertTrue(folio != null && !folio.isBlank());
    }

    @Test
    void enDemoSeRechazanCorreosQueNoSonFicticios() throws Exception {
        RegisterRequest externo = registro("persona@escuela-real.mx");
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(externo)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        assertEquals(0, cuenta("usuarios"));
    }

    private RegisterRequest registro(String correo) {
        return new RegisterRequest("Persona Ficticia", correo, 20, PASSWORD,
                new RegisterLegal(TERMS, true, PRIVACY, true, List.of()));
    }

    private void insertarDemo(UUID id, String tipo, String texto) {
        String contenido = "> **" + LegalPublicationConfig.AVISO_DEMO + "**\n\n" + texto;
        jdbc.update("INSERT INTO versiones_documentos_legales "
                        + "(id, tipo_documento, version_documento, contenido, hash_contenido, fecha_publicacion, activo) "
                        + "VALUES (?, ?, ?, ?, ?, now(), true)",
                id, tipo, "1.0.0-demo", contenido, LegalDocumentIntegrity.sha256(contenido));
    }

    private long cuenta(String tabla) {
        return jdbc.queryForObject("SELECT count(*) FROM " + tabla, Long.class);
    }
}
