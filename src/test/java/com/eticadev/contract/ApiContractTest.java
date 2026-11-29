package com.eticadev.contract;

import com.eticadev.integration.PostgresSpringBaseTest;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Cobertura del contrato público y separación de rutas públicas/protegidas. */
@AutoConfigureMockMvc
class ApiContractTest extends PostgresSpringBaseTest {

    private static final List<String> PATHS = List.of(
            "/app/rules",
            "/legal/documents/current", "/legal/documents/{documentId}",
            "/auth/register", "/auth/login", "/auth/refresh", "/auth/logout",
            "/users/me", "/users/me/password", "/users/me/deletion-request",
            "/users/me/privacy/records", "/users/me/consents", "/users/me/consents/{purposeKey}",
            "/arco/requests", "/arco/requests/{requestId}",
            "/home", "/levels", "/levels/{levelId}", "/lessons/{lessonId}",
            "/lessons/{lessonId}/assessment-session", "/levels/{levelId}/challenge-session",
            "/evaluations/submit", "/evaluations/attempts", "/evaluations/attempts/{attemptId}",
            "/users/me/progress", "/users/me/energy", "/users/me/xp/events",
            "/badges", "/badges/{badgeId}",
            "/games/options", "/games/sessions", "/games/sessions/{sessionId}",
            "/games/sessions/{sessionId}/actions", "/games/sessions/{sessionId}/abandon",
            "/users/me/games/sessions");

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper json;

    @Test
    void openApiDocumentaLos35PathsDelContrato() throws Exception {
        String cuerpo = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        Set<String> documentados = new HashSet<>();
        json.readTree(cuerpo).get("paths").fieldNames().forEachRemaining(documentados::add);
        List<String> esperados = PATHS.stream().map(p -> "/api/v1" + p).toList();
        assertTrue(documentados.containsAll(esperados),
                "Faltan paths: " + esperados.stream().filter(p -> !documentados.contains(p)).toList());
    }

    @Test
    void rutasPublicasYProtegidasSeRespetan() throws Exception {
        mockMvc.perform(get("/api/v1/app/rules")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/legal/documents/current").param("type", "TERMS"))
                .andExpect(result -> assertNotEquals(401, result.getResponse().getStatus()));
        mockMvc.perform(get("/api/v1/home")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/users/me/progress")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/games/options")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/badges")).andExpect(status().isUnauthorized());
    }

    @Test
    void erroresUsanElFormatoApiError() throws Exception {
        mockMvc.perform(get("/api/v1/legal/documents/current").param("type", "INVALIDO"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").exists())
                .andExpect(jsonPath("$.requestId").exists());
    }
}
