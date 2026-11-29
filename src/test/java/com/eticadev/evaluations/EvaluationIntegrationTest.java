package com.eticadev.evaluations;

import com.eticadev.activities.port.ActivityGenerationPort;
import com.eticadev.activities.port.ActivityGenerationPort.GameType;
import com.eticadev.activities.port.ActivityGenerationPort.GenerationDraft;
import com.eticadev.auth.dto.LoginRequest;
import com.eticadev.auth.dto.RegisterLegal;
import com.eticadev.auth.dto.RegisterRequest;
import com.eticadev.integration.PostgresSpringBaseTest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Ciclo completo de evaluación contra PostgreSQL real y generador falso. */
@AutoConfigureMockMvc
class EvaluationIntegrationTest extends PostgresSpringBaseTest {

    private static final UUID TERMS = UUID.fromString("00000000-0000-4000-8000-000000000080");
    private static final UUID PRIVACY = UUID.fromString("00000000-0000-4000-8000-000000000090");
    private static final String PASSWORD = "EjemploSeguro2026!";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper json;
    @Autowired private JdbcTemplate jdbc;
    @MockBean private ActivityGenerationPort generator;

    private String access;
    private UUID usuarioId;
    private UUID nivel1;
    private UUID leccion1;
    private UUID version1;

    @BeforeEach
    void preparar() throws Exception {
        jdbc.execute("TRUNCATE TABLE intentos_evaluacion, sesiones_evaluacion, registros_idempotencia, "
                + "variantes_fuentes, progreso_leccion, progreso_nivel, estado_energia, eventos_xp, "
                + "insignias_usuario, usuarios, versiones_documentos_legales, aceptaciones_legales, "
                + "registros_privacidad, sesiones_autenticacion, variantes_actividad RESTART IDENTITY CASCADE");
        insertarLegal(TERMS, "terminos");
        insertarLegal(PRIVACY, "privacidad");
        String email = "evaluacion-" + UUID.randomUUID() + "@ejemplo.com";
        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(new RegisterRequest("Persona Ejemplo", email, 20,
                                PASSWORD, new RegisterLegal(TERMS, true, PRIVACY, true, List.of())))))
                .andExpect(status().isCreated());
        MvcResult login = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(new LoginRequest(email, PASSWORD))))
                .andExpect(status().isOk()).andReturn();
        access = json.readTree(login.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .get("accessToken").asText();
        usuarioId = jdbc.queryForObject("SELECT id FROM usuarios WHERE correo_normalizado = ?",
                UUID.class, email);
        nivel1 = jdbc.queryForObject("SELECT id FROM niveles ORDER BY orden LIMIT 1", UUID.class);
        leccion1 = jdbc.queryForObject("SELECT id FROM lecciones WHERE nivel_id = ? ORDER BY posicion LIMIT 1",
                UUID.class, nivel1);
        version1 = jdbc.queryForObject("SELECT id FROM versiones_leccion WHERE leccion_id = ?",
                UUID.class, leccion1);
        when(generator.generate(any())).thenAnswer(inv -> {
            var peticion = inv.getArgument(0, com.eticadev.activities.port.ActivityGenerationPort.GenerationRequest.class);
            int items = peticion.itemCount();
            return new GenerationDraft(publico(items).toString(), claves(items).toString(),
                    peticion.contentVersionIds(), 1, "modelo-falso");
        });
    }

    @Test
    void cuatroDeCincoApruebaConsumoCeroYDa100XpUnaSolaVez() throws Exception {
        String token = prepararLeccion("prep-aprobado-123456");
        String respuesta = enviar(token, respuestas(5, 4), "envio-aprobado-123456");

        assertTrue(respuesta.contains("\"passed\":true"));
        assertTrue(respuesta.contains("\"correctCount\":4"));
        assertTrue(respuesta.contains("\"xpAwarded\":100"));
        assertTrue(respuesta.contains("\"energySpent\":0"));
        assertEquals("aprobada", jdbc.queryForObject(
                "SELECT estado FROM progreso_leccion WHERE usuario_id = ? AND leccion_id = ?",
                String.class, usuarioId, leccion1));
        assertEquals(100, jdbc.queryForObject(
                "SELECT SUM(cantidad) FROM eventos_xp WHERE usuario_id = ? AND clave_origen = ?",
                Integer.class, usuarioId, "lesson:" + leccion1));
        assertEquals(4, jdbc.queryForObject("SELECT energia_actual FROM estado_energia WHERE usuario_id = ?",
                Integer.class, usuarioId));
    }

    @Test
    void tresDeCincoRepruebaConsumeUnaEnergiaYNoDaXp() throws Exception {
        String token = prepararLeccion("prep-fallo-1234567890");
        String respuesta = enviar(token, respuestas(5, 3), "envio-fallo-1234567890");

        assertTrue(respuesta.contains("\"passed\":false"));
        assertTrue(respuesta.contains("\"energySpent\":1"));
        assertTrue(respuesta.contains("\"xpAwarded\":0"));
        assertEquals(3, jdbc.queryForObject("SELECT energia_actual FROM estado_energia WHERE usuario_id = ?",
                Integer.class, usuarioId));
    }

    @Test
    void mismoIdempotencyKeyDevuelveMismoResultadoYOtraCargaDa409() throws Exception {
        String token = prepararLeccion("prep-idem-1234567890");
        String primera = enviar(token, respuestas(5, 4), "envio-idem-1234567890");
        String repetida = enviar(token, respuestas(5, 4), "envio-idem-1234567890");

        assertEquals(primera, repetida);
        assertEquals(1L, jdbc.queryForObject("SELECT count(*) FROM intentos_evaluacion WHERE usuario_id = ?",
                Long.class, usuarioId));

        mockMvc.perform(post("/api/v1/evaluations/submit")
                        .header("Authorization", "Bearer " + access)
                        .header("Idempotency-Key", "envio-idem-1234567890")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(new com.eticadev.evaluations.dto.EvaluationDtos
                                .AssessmentSubmission(token, respuestasNodos(5, 2)))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_CONFLICT"));
    }

    @Test
    void reutilizarTokenDeSesionConsumidaDa409() throws Exception {
        String token = prepararLeccion("prep-consumida-12345");
        enviar(token, respuestas(5, 4), "envio-uno-1234567890");
        mockMvc.perform(post("/api/v1/evaluations/submit")
                        .header("Authorization", "Bearer " + access)
                        .header("Idempotency-Key", "envio-dos-1234567890")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(new com.eticadev.evaluations.dto.EvaluationDtos
                                .AssessmentSubmission(extraerToken(token), respuestasNodos(5, 4)))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SESSION_ALREADY_CONSUMED"));
    }

    @Test
    void desafioConSeisDeOchoApruebaYDa200Xp() throws Exception {
        List<UUID> lecciones = jdbc.queryForList(
                "SELECT id FROM lecciones WHERE nivel_id = ? ORDER BY posicion", UUID.class, nivel1);
        for (UUID leccion : lecciones) {
            jdbc.update("INSERT INTO progreso_leccion(id, usuario_id, leccion_id, estado, "
                            + "fecha_primera_aprobacion) VALUES (?, ?, ?, 'aprobada', now())",
                    UUID.randomUUID(), usuarioId, leccion);
        }
        String token = prepararDesafio("prep-desafio-123456");
        String respuesta = enviar(token, respuestas(8, 6), "envio-desafio-123456");

        assertTrue(respuesta.contains("\"passed\":true"));
        assertTrue(respuesta.contains("\"xpAwarded\":200"));
        assertEquals(200, jdbc.queryForObject(
                "SELECT SUM(cantidad) FROM eventos_xp WHERE usuario_id = ? AND clave_origen = ?",
                Integer.class, usuarioId, "level:" + nivel1));
        assertEquals("aprobado", jdbc.queryForObject(
                "SELECT estado FROM progreso_nivel WHERE usuario_id = ? AND nivel_id = ?",
                String.class, usuarioId, nivel1));
    }

    @Test
    void sinEnergiaNoPermitePreparar() throws Exception {
        jdbc.update("INSERT INTO estado_energia(usuario_id, energia_actual) VALUES (?, 0)", usuarioId);
        mockMvc.perform(post("/api/v1/lessons/{id}/assessment-session", leccion1)
                        .header("Authorization", "Bearer " + access)
                        .header("Idempotency-Key", "prep-sin-energia-1234"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("NO_ENERGY"));
    }

    @Test
    void historialDeIntentosEsSoloDelTitular() throws Exception {
        String token = prepararLeccion("prep-historial-12345");
        String cuerpo = enviar(token, respuestas(5, 4), "envio-historial-12345");
        UUID intentoId = UUID.fromString(json.readTree(cuerpo).get("attemptId").asText());

        mockMvc.perform(get("/api/v1/evaluations/attempts").header("Authorization", "Bearer " + access))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1));
        mockMvc.perform(get("/api/v1/evaluations/attempts/{id}", intentoId)
                        .header("Authorization", "Bearer " + access))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.correctCount").value(4));
        mockMvc.perform(get("/api/v1/evaluations/attempts/{id}", UUID.randomUUID())
                        .header("Authorization", "Bearer " + access))
                .andExpect(status().isNotFound());
    }

    private String prepararLeccion(String clave) throws Exception {
        return mockMvc.perform(post("/api/v1/lessons/{id}/assessment-session", leccion1)
                        .header("Authorization", "Bearer " + access)
                        .header("Idempotency-Key", clave))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalItems").value(5))
                .andExpect(jsonPath("$.minCorrect").value(4))
                .andExpect(jsonPath("$.activity.type").value("QUIZ"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private String prepararDesafio(String clave) throws Exception {
        return mockMvc.perform(post("/api/v1/levels/{id}/challenge-session", nivel1)
                        .header("Authorization", "Bearer " + access)
                        .header("Idempotency-Key", clave))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalItems").value(8))
                .andExpect(jsonPath("$.minCorrect").value(6))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private String enviar(String token, String cuerpoRespuestas, String clave) throws Exception {
        return mockMvc.perform(post("/api/v1/evaluations/submit")
                        .header("Authorization", "Bearer " + access)
                        .header("Idempotency-Key", clave)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"assessmentToken\":\"" + extraerToken(token)
                                + "\",\"answers\":" + cuerpoRespuestas + "}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private String extraerToken(String sesionJson) throws Exception {
        return json.readTree(sesionJson).get("assessmentToken").asText();
    }

    private String respuestas(int total, int correctas) throws Exception {
        return json.writeValueAsString(respuestasNodos(total, correctas));
    }

    private List<JsonNode> respuestasNodos(int total, int correctas) {
        ArrayNode respuestas = json.createArrayNode();
        for (int i = 0; i < total; i++) {
            ObjectNode respuesta = respuestas.addObject();
            respuesta.put("type", "QUIZ");
            respuesta.put("itemId", "q" + i);
            boolean acierto = i < correctas;
            int esperado = i % 2;
            respuesta.put("optionId", acierto ? (esperado == 0 ? "a" : "b") : (esperado == 0 ? "b" : "a"));
        }
        List<JsonNode> nodos = new java.util.ArrayList<>();
        respuestas.forEach(nodos::add);
        return nodos;
    }

    private ObjectNode publico(int items) {
        ObjectNode actividad = json.createObjectNode();
        actividad.put("type", "QUIZ");
        ArrayNode preguntas = actividad.putArray("questions");
        for (int i = 0; i < items; i++) {
            ObjectNode pregunta = preguntas.addObject();
            pregunta.put("id", "q" + i);
            pregunta.put("prompt", "Pregunta " + i);
            ArrayNode opciones = pregunta.putArray("options");
            ObjectNode a = opciones.addObject();
            a.put("id", "a");
            a.put("text", "Opción A");
            ObjectNode b = opciones.addObject();
            b.put("id", "b");
            b.put("text", "Opción B");
        }
        return actividad;
    }

    private ObjectNode claves(int items) {
        ObjectNode claves = json.createObjectNode();
        ArrayNode respuestas = claves.putArray("answers");
        for (int i = 0; i < items; i++) {
            respuestas.add(i % 2);
        }
        return claves;
    }

    private void insertarLegal(UUID id, String tipo) {
        jdbc.update("INSERT INTO versiones_documentos_legales "
                        + "(id, tipo_documento, version_documento, contenido, hash_contenido, fecha_publicacion, activo) "
                        + "VALUES (?, ?, ?, ?, ?, now(), true)",
                id, tipo, "v1", "Contenido de prueba", "0".repeat(64));
    }
}
