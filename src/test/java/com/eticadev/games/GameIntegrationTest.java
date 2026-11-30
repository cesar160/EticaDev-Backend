package com.eticadev.games;

import com.eticadev.activities.port.ActivityGenerationPort;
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

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Repaso sin energía, recompensa única y endpoints de gamificación. */
@AutoConfigureMockMvc
class GameIntegrationTest extends PostgresSpringBaseTest {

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

    @BeforeEach
    void preparar() throws Exception {
        jdbc.execute("TRUNCATE TABLE sesiones_repaso, intentos_evaluacion, sesiones_evaluacion, "
                + "registros_idempotencia, variantes_fuentes, progreso_leccion, progreso_nivel, "
                + "estado_energia, eventos_xp, insignias_usuario, usuarios, versiones_documentos_legales, "
                + "aceptaciones_legales, registros_privacidad, sesiones_autenticacion, variantes_actividad "
                + "RESTART IDENTITY CASCADE");
        insertarLegal(TERMS, "terminos");
        insertarLegal(PRIVACY, "privacidad");
        String email = "juego-" + UUID.randomUUID() + "@ejemplo.com";
        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(new RegisterRequest("Persona Ejemplo", email, 20,
                                PASSWORD, new RegisterLegal(TERMS, true, PRIVACY, true, List.of())))))
                .andExpect(status().isCreated());
        var login = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(new LoginRequest(email, PASSWORD))))
                .andExpect(status().isOk()).andReturn();
        access = json.readTree(login.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .get("accessToken").asText();
        usuarioId = jdbc.queryForObject("SELECT id FROM usuarios WHERE correo_normalizado = ?", UUID.class, email);
        nivel1 = jdbc.queryForObject("SELECT id FROM niveles ORDER BY orden LIMIT 1", UUID.class);
        leccion1 = jdbc.queryForObject("SELECT id FROM lecciones WHERE nivel_id = ? ORDER BY posicion LIMIT 1",
                UUID.class, nivel1);
        jdbc.update("INSERT INTO progreso_leccion(id, usuario_id, leccion_id, estado, fecha_primera_aprobacion) "
                + "VALUES (?, ?, ?, 'aprobada', now())", UUID.randomUUID(), usuarioId, leccion1);
        when(generator.generate(any())).thenAnswer(inv -> {
            var peticion = inv.getArgument(0, com.eticadev.activities.port.ActivityGenerationPort.GenerationRequest.class);
            return new GenerationDraft(publico(peticion.itemCount()).toString(),
                    claves(peticion.itemCount()).toString(), peticion.contentVersionIds(), 1, "modelo-falso");
        });
    }

    @Test
    void opcionesDeRepasoConLeccionCompletada() throws Exception {
        mockMvc.perform(get("/api/v1/games/options").header("Authorization", "Bearer " + access))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.supportedTypes.length()").value(3))
                .andExpect(jsonPath("$.generalAvailable").value(true))
                .andExpect(jsonPath("$.availableLevelIds[0]").value(nivel1.toString()))
                .andExpect(jsonPath("$.energyCost").value(0))
                .andExpect(jsonPath("$.firstWinXp").value(20));
    }

    @Test
    void primeraVictoriaDa20XpLaSegundaCeroYNoGastaEnergia() throws Exception {
        UUID primera = iniciar("iniciar-quiz-uno-1234");
        for (int i = 0; i < 5; i++) {
            responder(primera, "accion-quiz-uno-" + i + "-xx", "q" + i, esperado(i, i == 4));
        }

        String resultado = mockMvc.perform(get("/api/v1/games/sessions/{id}", primera)
                        .header("Authorization", "Bearer " + access))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.progress.completedItems").value(5))
                .andExpect(jsonPath("$.result.success").value(true))
                .andExpect(jsonPath("$.result.correctCount").value(4))
                .andExpect(jsonPath("$.result.xpAwarded").value(20))
                .andExpect(jsonPath("$.result.energySpent").value(0))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertTrue(resultado.contains("\"xpAwarded\":20"));
        assertEquals(20, jdbc.queryForObject(
                "SELECT SUM(cantidad) FROM eventos_xp WHERE usuario_id = ? AND clave_origen = 'review:quiz:GENERAL'",
                Integer.class, usuarioId));
        assertEquals(4, jdbc.queryForObject(
                "SELECT COALESCE((SELECT energia_actual FROM estado_energia WHERE usuario_id = ?), 4)",
                Integer.class, usuarioId));

        UUID segunda = iniciar("iniciar-quiz-dos-1234");
        for (int i = 0; i < 5; i++) {
            responder(segunda, "accion-quiz-dos-" + i + "-xx", "q" + i, esperado(i, i == 4));
        }
        mockMvc.perform(get("/api/v1/games/sessions/{id}", segunda).header("Authorization", "Bearer " + access))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.xpAwarded").value(0));
    }

    @Test
    void accionDeOtroJuegoSeRechaza() throws Exception {
        UUID sesion = iniciar("iniciar-quiz-tres-123");
        mockMvc.perform(post("/api/v1/games/sessions/{id}/actions", sesion)
                        .header("Authorization", "Bearer " + access)
                        .header("Idempotency-Key", "accion-invalida-123456")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":{\"type\":\"LETTER_GUESS\",\"puzzleId\":\"p1\",\"letter\":\"A\"}}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("INVALID_ACTIVITY_RESPONSE"));
    }

    @Test
    void abandonarNoDaXpYElHistorialEsPropio() throws Exception {
        UUID sesion = iniciar("iniciar-abandono-1234");
        mockMvc.perform(post("/api/v1/games/sessions/{id}/abandon", sesion)
                        .header("Authorization", "Bearer " + access))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/games/sessions/{id}", sesion).header("Authorization", "Bearer " + access))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ABANDONED"))
                .andExpect(jsonPath("$.result").doesNotExist());
        mockMvc.perform(get("/api/v1/users/me/games/sessions").header("Authorization", "Bearer " + access))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM eventos_xp WHERE usuario_id = ?",
                Integer.class, usuarioId));
    }

    @Test
    void energiaXpEInsigniasSeConsultanSinModificar() throws Exception {
        mockMvc.perform(get("/api/v1/users/me/energy").header("Authorization", "Bearer " + access))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.current").value(4))
                .andExpect(jsonPath("$.maximum").value(4));
        mockMvc.perform(get("/api/v1/users/me/xp/events").header("Authorization", "Bearer " + access))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(0));
        mockMvc.perform(get("/api/v1/badges").header("Authorization", "Bearer " + access))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(10))
                .andExpect(jsonPath("$.earnedCount").value(0));
        mockMvc.perform(get("/api/v1/badges/{id}", "BDG_01").header("Authorization", "Bearer " + access))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("BDG_01"));

        jdbc.update("INSERT INTO insignias_usuario(id, usuario_id, insignia_id) VALUES (?, ?, 'BDG_01')",
                UUID.randomUUID(), usuarioId);
        mockMvc.perform(get("/api/v1/badges").header("Authorization", "Bearer " + access))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.earnedCount").value(1));
    }

    private UUID iniciar(String clave) throws Exception {
        String cuerpo = mockMvc.perform(post("/api/v1/games/sessions")
                        .header("Authorization", "Bearer " + access)
                        .header("Idempotency-Key", clave)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"gameType\":\"QUIZ\",\"mode\":\"GENERAL\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.activity.type").value("QUIZ"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return UUID.fromString(json.readTree(cuerpo).get("id").asText());
    }

    private void responder(UUID sesion, String clave, String itemId, String optionId) throws Exception {
        mockMvc.perform(post("/api/v1/games/sessions/{id}/actions", sesion)
                        .header("Authorization", "Bearer " + access)
                        .header("Idempotency-Key", clave)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(java.util.Map.of("action",
                                java.util.Map.of("type", "QUIZ_CHOICE", "itemId", itemId, "optionId", optionId)))))
                .andExpect(status().isOk());
    }

    private String esperado(int indice, boolean incorrecto) {
        String correcto = indice % 2 == 0 ? "a" : "b";
        return incorrecto ? (correcto.equals("a") ? "b" : "a") : correcto;
    }

    private JsonNode publico(int items) {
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

    private JsonNode claves(int items) {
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
