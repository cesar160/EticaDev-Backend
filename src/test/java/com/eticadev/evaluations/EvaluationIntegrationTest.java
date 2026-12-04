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
    private static final List<String> PALABRAS = List.of(
            "ETICA", "DATOS", "PRIVACIDAD", "SEGURIDAD", "LICENCIA", "ACCESO");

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
        jdbc.update("UPDATE lecciones SET tipo_actividad_final = 'QUIZ' WHERE id = ?", leccion1);
        when(generator.generate(any())).thenAnswer(inv -> {
            var peticion = inv.getArgument(0, com.eticadev.activities.port.ActivityGenerationPort.GenerationRequest.class);
            int items = peticion.itemCount();
            String publico;
            String claves;
            switch (peticion.gameType()) {
                case SOPA -> { publico = publicoSopa(items).toString(); claves = clavesSopa(items).toString(); }
                case AHORCADO -> { publico = publicoAhorcado(items).toString(); claves = clavesAhorcado(items).toString(); }
                default -> { publico = publico(items).toString(); claves = claves(items).toString(); }
            }
            return new GenerationDraft(publico, claves, peticion.contentVersionIds(), 3, "modelo-falso");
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

    @Test
    void leccionConSopaCalificaSeleccionesYTotalSeis() throws Exception {
        String token = prepararLeccionTipo("prep-sopa-1234567890", "SOPA", "WORD_SEARCH", 6);
        String respuesta = enviar(token, respuestasSopa(6, 4), "envio-sopa-1234567890");

        assertTrue(respuesta.contains("\"passed\":true"));
        assertTrue(respuesta.contains("\"correctCount\":4"));
        assertTrue(respuesta.contains("\"totalItems\":6"));
        assertTrue(respuesta.contains("\"energySpent\":0"));
    }

    @Test
    void leccionConAhorcadoCalificaLetrasYTotalCinco() throws Exception {
        String token = prepararLeccionTipo("prep-ahorcado-123456", "AHORCADO", "HANGMAN", 5);
        assertFalse(json.readTree(token).path("activity").has("terms"));
        String respuesta = enviar(token, respuestasAhorcado(5, 4), "envio-ahorcado-123456");

        assertTrue(respuesta.contains("\"passed\":true"));
        assertTrue(respuesta.contains("\"correctCount\":4"));
        assertTrue(respuesta.contains("\"totalItems\":5"));
        assertTrue(respuesta.contains("\"energySpent\":0"));
    }

    @Test
    void ahorcadoNoApruebaConAlfabetoTrasAgotarErrores() throws Exception {
        String token = prepararLeccionTipo("prep-abuso-ahorcado-123456", "AHORCADO", "HANGMAN", 5);
        ArrayNode respuestas = json.createArrayNode();
        for (int i = 0; i < 5; i++) {
            ArrayNode letras = respuestas.addObject().put("type", "HANGMAN")
                    .put("itemId", "h" + i).putArray("guessedLetters");
            "BDFGHJKLMNPQRSUVWXYZÑETICAO".chars()
                    .mapToObj(c -> String.valueOf((char) c)).forEach(letras::add);
        }
        String respuesta = enviar(token, respuestas.toString(), "envio-abuso-ahorcado-123456");
        assertTrue(respuesta.contains("\"passed\":false"));
        assertTrue(respuesta.contains("\"correctCount\":0"));
    }

    @Test
    void reveladoAhorcadoAcompanaAlJugadorSinConsumirLaSesion() throws Exception {
        String token = prepararLeccionTipo("prep-revelar-123456", "AHORCADO", "HANGMAN", 5);

        String acierto = revelar(token, "h0", "E");
        assertEquals("E____", json.readTree(acierto).path("revealedMask").asText());
        assertEquals(6, json.readTree(acierto).path("mistakesRemaining").asInt());
        assertFalse(json.readTree(acierto).path("finished").asBoolean());

        String fallo = revelar(token, "h0", "E", "B");
        assertEquals("E____", json.readTree(fallo).path("revealedMask").asText());
        assertEquals(5, json.readTree(fallo).path("mistakesRemaining").asInt());

        String completa = revelar(token, "h0", "E", "T", "I", "C", "A");
        assertEquals("ETICA", json.readTree(completa).path("revealedMask").asText());
        assertTrue(json.readTree(completa).path("finished").asBoolean());
        assertTrue(json.readTree(completa).path("won").asBoolean());

        // El revelado no consume la sesión: el envío oficial sigue disponible.
        String envio = enviar(token, respuestasAhorcado(5, 5), "envio-revelar-123456");
        assertTrue(envio.contains("\"passed\":true"));
    }

    @Test
    void reveladoAhorcadoAgotaIntentosSinConsumirLaSesion() throws Exception {
        String token = prepararLeccionTipo("prep-revelar-perder-123456", "AHORCADO", "HANGMAN", 5);

        String perdida = revelar(token, "h0", "B", "D", "F", "G", "H", "J");
        assertEquals(0, json.readTree(perdida).path("mistakesRemaining").asInt());
        assertTrue(json.readTree(perdida).path("finished").asBoolean());
        assertFalse(json.readTree(perdida).path("won").asBoolean());
    }

    @Test
    void respuestasDeOtroJuegoSeRechazan() throws Exception {
        String token = prepararLeccionTipo("prep-rechazo-123456", "SOPA", "WORD_SEARCH", 6);
        mockMvc.perform(post("/api/v1/evaluations/submit")
                        .header("Authorization", "Bearer " + access)
                        .header("Idempotency-Key", "envio-rechazo-123456")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"assessmentToken\":\"" + extraerToken(token)
                                + "\",\"answers\":[{\"type\":\"WORD_SEARCH\",\"itemId\":\"w0\","
                                + "\"startRow\":0,\"startCol\":0,\"endRow\":0,\"endCol\":4}]}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("INVALID_ACTIVITY_RESPONSE"));
    }

    @Test
    void quizNoAceptaRepetirUnAciertoParaAprobar() throws Exception {
        String token = prepararLeccion("prep-duplicado-123456");
        JsonNode actividad = json.readTree(token).path("activity");
        String itemId = actividad.path("questions").get(0).path("id").asText();
        String optionId = actividad.path("questions").get(0).path("options").get(0).path("id").asText();
        ArrayNode respuestas = json.createArrayNode();
        for (int i = 0; i < 5; i++) {
            respuestas.addObject().put("type", "QUIZ").put("itemId", itemId).put("optionId", optionId);
        }
        mockMvc.perform(post("/api/v1/evaluations/submit")
                        .header("Authorization", "Bearer " + access)
                        .header("Idempotency-Key", "envio-duplicado-123456")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"assessmentToken\":\"" + extraerToken(token)
                                + "\",\"answers\":" + respuestas + "}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("INVALID_ACTIVITY_RESPONSE"));
    }

    private String prepararLeccionTipo(String clave, String tipoLeccion, String tipoActividad, int total) throws Exception {
        jdbc.update("UPDATE lecciones SET tipo_actividad_final = ? WHERE id = ?", tipoLeccion, leccion1);
        return mockMvc.perform(post("/api/v1/lessons/{id}/assessment-session", leccion1)
                        .header("Authorization", "Bearer " + access)
                        .header("Idempotency-Key", clave))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalItems").value(total))
                .andExpect(jsonPath("$.minCorrect").value(4))
                .andExpect(jsonPath("$.activity.type").value(tipoActividad))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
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

    private String revelar(String token, String itemId, String... letras) throws Exception {
        ObjectNode cuerpo = json.createObjectNode();
        cuerpo.put("assessmentToken", extraerToken(token));
        cuerpo.put("itemId", itemId);
        ArrayNode lista = cuerpo.putArray("guessedLetters");
        for (String letra : letras) lista.add(letra);
        return mockMvc.perform(post("/api/v1/evaluations/reveal")
                        .header("Authorization", "Bearer " + access)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo.toString()))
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
            opciones.addObject().put("id", "c").put("text", "Opción C");
            opciones.addObject().put("id", "d").put("text", "Opción D");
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

    private ObjectNode publicoSopa(int items) {
        ObjectNode actividad = json.createObjectNode();
        actividad.put("type", "WORD_SEARCH");
        ArrayNode palabras = actividad.putArray("words");
        ArrayNode objetivo = actividad.putArray("targetWords");
        int tamaño = PALABRAS.stream().limit(items).mapToInt(String::length).max().orElse(8);
        for (int i = 0; i < items; i++) {
            ObjectNode palabra = palabras.addObject();
            palabra.put("id", "w" + i);
            palabra.put("word", PALABRAS.get(i));
            palabra.put("label", PALABRAS.get(i));
            palabra.put("hint", "Pista de demostración " + (i + 1));
            objetivo.add(palabra.deepCopy());
        }
        ArrayNode celdas = actividad.putArray("cells");
        for (int fila = 0; fila < tamaño; fila++) {
            ArrayNode filaNode = celdas.addArray();
            String palabra = fila < items ? PALABRAS.get(fila) : "";
            for (int col = 0; col < tamaño; col++) {
                filaNode.add(col < palabra.length() ? String.valueOf(palabra.charAt(col)) : "X");
            }
        }
        return actividad;
    }

    private ObjectNode clavesSopa(int items) {
        ObjectNode claves = json.createObjectNode();
        ArrayNode palabras = claves.putArray("words");
        for (int i = 0; i < items; i++) palabras.addObject().put("word", PALABRAS.get(i));
        return claves;
    }

    private ObjectNode publicoAhorcado(int items) {
        ObjectNode actividad = json.createObjectNode();
        actividad.put("type", "HANGMAN");
        ArrayNode terminos = actividad.putArray("terms");
        for (int i = 0; i < items; i++) {
            ObjectNode termino = terminos.addObject();
            termino.put("id", "h" + i);
            termino.put("term", PALABRAS.get(i));
            termino.put("word", PALABRAS.get(i));
            termino.put("hint", "Pista de demostración " + (i + 1));
        }
        ArrayNode puzzles = actividad.putArray("puzzles");
        for (int i = 0; i < items; i++) {
            ObjectNode puzzle = puzzles.addObject();
            puzzle.put("id", "h" + i);
            puzzle.put("hint", "Pista de demostración " + (i + 1));
            puzzle.put("wordLength", PALABRAS.get(i).length());
            puzzle.put("maxMistakes", 6);
        }
        return actividad;
    }

    private ObjectNode clavesAhorcado(int items) {
        ObjectNode claves = json.createObjectNode();
        ArrayNode palabras = claves.putArray("words");
        for (int i = 0; i < items; i++) palabras.addObject().put("word", PALABRAS.get(i));
        return claves;
    }

    private String respuestasSopa(int total, int correctas) throws Exception {
        ArrayNode respuestas = json.createArrayNode();
        for (int i = 0; i < total; i++) {
            int fila = i < correctas ? i : (i + 1) % total;
            ObjectNode respuesta = respuestas.addObject();
            respuesta.put("type", "WORD_SEARCH");
            respuesta.put("itemId", "w" + i);
            respuesta.put("startRow", fila);
            respuesta.put("startCol", 0);
            respuesta.put("endRow", fila);
            respuesta.put("endCol", PALABRAS.get(i).length() - 1);
        }
        return json.writeValueAsString(respuestas);
    }

    private String respuestasAhorcado(int total, int correctas) throws Exception {
        ArrayNode respuestas = json.createArrayNode();
        for (int i = 0; i < total; i++) {
            ObjectNode respuesta = respuestas.addObject();
            respuesta.put("type", "HANGMAN");
            respuesta.put("itemId", "h" + i);
            ArrayNode letras = respuesta.putArray("guessedLetters");
            String palabra = PALABRAS.get(i);
            if (i >= correctas) {
                letras.add(String.valueOf(palabra.charAt(0)));
            } else {
                palabra.chars().mapToObj(c -> String.valueOf((char) c)).distinct().forEach(letras::add);
            }
        }
        return json.writeValueAsString(respuestas);
    }

    private void insertarLegal(UUID id, String tipo) {
        jdbc.update("INSERT INTO versiones_documentos_legales "
                        + "(id, tipo_documento, version_documento, contenido, hash_contenido, fecha_publicacion, activo) "
                        + "VALUES (?, ?, ?, ?, ?, now(), true)",
                id, tipo, "v1", "Contenido de prueba", "0".repeat(64));
    }
}
