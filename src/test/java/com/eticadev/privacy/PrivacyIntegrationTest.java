package com.eticadev.privacy;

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
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Constancias, consentimientos y ARCO sin plazos ni finalidades inventadas. */
@AutoConfigureMockMvc
class PrivacyIntegrationTest extends PostgresSpringBaseTest {

    private static final UUID TERMS = UUID.fromString("00000000-0000-4000-8000-000000000080");
    private static final UUID PRIVACY = UUID.fromString("00000000-0000-4000-8000-000000000090");
    private static final String PASSWORD = "EjemploSeguro2026!";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper json;
    @Autowired private JdbcTemplate jdbc;

    private String access;
    private UUID usuarioId;

    @BeforeEach
    void preparar() throws Exception {
        jdbc.execute("TRUNCATE TABLE solicitudes_arco, eventos_solicitud_arco, registros_idempotencia, "
                + "registros_privacidad, aceptaciones_legales, usuarios, versiones_documentos_legales, "
                + "sesiones_autenticacion RESTART IDENTITY CASCADE");
        insertarLegal(TERMS, "terminos");
        insertarLegal(PRIVACY, "privacidad");
        usuarioId = registrar("privacidad-" + UUID.randomUUID() + "@ejemplo.com");
        access = entrar(correo(usuarioId));
    }

    @Test
    void constanciasDelRegistroSonDelTitular() throws Exception {
        String cuerpo = mockMvc.perform(get("/api/v1/users/me/privacy/records")
                        .header("Authorization", "Bearer " + access))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertEquals("NOTICE_PRESENTED", json.readTree(cuerpo).get("items").get(0).get("type").asText());
        assertEquals("NOTICE_READ_ACKNOWLEDGED", json.readTree(cuerpo).get("items").get(1).get("type").asText());
    }

    @Test
    void noSeInventanFinalidadesOpcionales() throws Exception {
        mockMvc.perform(get("/api/v1/users/me/consents").header("Authorization", "Bearer " + access))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(0));
        mockMvc.perform(put("/api/v1/users/me/consents/marketing")
                        .header("Authorization", "Bearer " + access)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"granted\":true}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
        assertEquals(2, jdbc.queryForObject("SELECT count(*) FROM registros_privacidad WHERE usuario_id = ?",
                Integer.class, usuarioId));
    }

    @Test
    void solicitudArcoSeRegistraYEsSoloDelTitular() throws Exception {
        String cuerpo = mockMvc.perform(post("/api/v1/arco/requests")
                        .header("Authorization", "Bearer " + access)
                        .header("Idempotency-Key", "arco-acceso-12345678")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"right\":\"ACCESS\",\"reasonCode\":\"CONSULTA_DATOS\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("RECEIVED"))
                .andExpect(jsonPath("$.right").value("ACCESS"))
                .andExpect(jsonPath("$.responseDueAt").exists())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        var receipt = json.readTree(cuerpo);
        UUID requestId = UUID.fromString(receipt.get("requestId").asText());

        assertEquals("ejercicio_arco", jdbc.queryForObject(
                "SELECT origen_solicitud FROM solicitudes_arco WHERE id = ?", String.class, requestId));
        assertEquals("recibida", jdbc.queryForObject(
                "SELECT estado FROM solicitudes_arco WHERE id = ?", String.class, requestId));
        assertEquals(1L, jdbc.queryForObject("SELECT count(*) FROM eventos_solicitud_arco WHERE solicitud_id = ?",
                Long.class, requestId));

        mockMvc.perform(get("/api/v1/arco/requests").header("Authorization", "Bearer " + access))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1));
        mockMvc.perform(get("/api/v1/arco/requests/{id}", requestId).header("Authorization", "Bearer " + access))
                .andExpect(status().isOk());

        UUID otro = registrar("otro-" + UUID.randomUUID() + "@ejemplo.com");
        String otroAccess = entrar(correo(otro));
        mockMvc.perform(get("/api/v1/arco/requests/{id}", requestId).header("Authorization", "Bearer " + otroAccess))
                .andExpect(status().isNotFound());
    }

    @Test
    void cancelacionValidaContrasenaConfirmaYNoRestringeDeInmediato() throws Exception {
        String cuerpoMal = "{\"currentPassword\":\"Incorrecta2026!\",\"acknowledgedConsequences\":true}";
        mockMvc.perform(post("/api/v1/users/me/deletion-request")
                        .header("Authorization", "Bearer " + access)
                        .header("Idempotency-Key", "borrado-malo-1234567")
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpoMal))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/users/me/deletion-request")
                        .header("Authorization", "Bearer " + access)
                        .header("Idempotency-Key", "borrado-sin-confirmar-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"" + PASSWORD + "\",\"acknowledgedConsequences\":false}"))
                .andExpect(status().isBadRequest());

        String correcto = "{\"currentPassword\":\"" + PASSWORD + "\",\"acknowledgedConsequences\":true}";
        String primera = mockMvc.perform(post("/api/v1/users/me/deletion-request")
                        .header("Authorization", "Bearer " + access)
                        .header("Idempotency-Key", "borrado-bien-1234567")
                        .contentType(MediaType.APPLICATION_JSON).content(correcto))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("RECEIVED"))
                .andExpect(jsonPath("$.folio").exists())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String repetida = mockMvc.perform(post("/api/v1/users/me/deletion-request")
                        .header("Authorization", "Bearer " + access)
                        .header("Idempotency-Key", "borrado-bien-1234567")
                        .contentType(MediaType.APPLICATION_JSON).content(correcto))
                .andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertEquals(primera, repetida);

        assertEquals("cancelacion", jdbc.queryForObject(
                "SELECT tipo_derecho FROM solicitudes_arco WHERE usuario_id = ?", String.class, usuarioId));
        assertEquals("eliminar_cuenta_perfil", jdbc.queryForObject(
                "SELECT origen_solicitud FROM solicitudes_arco WHERE usuario_id = ?", String.class, usuarioId));
        assertEquals("activa", jdbc.queryForObject("SELECT estado_cuenta FROM usuarios WHERE id = ?",
                String.class, usuarioId));
        assertNotEquals(null, json.readTree(primera).get("message").asText());
    }

    private UUID registrar(String email) throws Exception {
        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(new RegisterRequest("Persona Ejemplo", email, 20,
                                PASSWORD, new RegisterLegal(TERMS, true, PRIVACY, true, List.of())))))
                .andExpect(status().isCreated());
        return jdbc.queryForObject("SELECT id FROM usuarios WHERE correo_normalizado = ?", UUID.class, email);
    }

    private String entrar(String email) throws Exception {
        var login = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(new LoginRequest(email, PASSWORD))))
                .andExpect(status().isOk()).andReturn();
        return json.readTree(login.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .get("accessToken").asText();
    }

    private String correo(UUID id) {
        return jdbc.queryForObject("SELECT correo_normalizado FROM usuarios WHERE id = ?", String.class, id);
    }

    private void insertarLegal(UUID id, String tipo) {
        jdbc.update("INSERT INTO versiones_documentos_legales "
                        + "(id, tipo_documento, version_documento, contenido, hash_contenido, fecha_publicacion, activo) "
                        + "VALUES (?, ?, ?, ?, ?, now(), true)",
                id, tipo, "v1", "Contenido de prueba", "0".repeat(64));
    }
}
