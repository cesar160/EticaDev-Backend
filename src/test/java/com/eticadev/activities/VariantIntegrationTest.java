package com.eticadev.activities;

import com.eticadev.activities.port.ActivityGenerationPort;
import com.eticadev.activities.port.ActivityGenerationPort.ContextType;
import com.eticadev.activities.port.ActivityGenerationPort.GameType;
import com.eticadev.activities.port.ActivityGenerationPort.GenerationDraft;
import com.eticadev.activities.port.ActivityGenerationPort.GenerationRequest;
import com.eticadev.activities.port.GenerationException;
import com.eticadev.common.ApiException;
import com.eticadev.integration.PostgresSpringBaseTest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.HashSet;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Persistencia y validacion de variantes con proveedor falso (sin red, sin credenciales). */
class VariantIntegrationTest extends PostgresSpringBaseTest {

    @Autowired private VariantService service;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private ObjectMapper json;
    @MockBean private ActivityGenerationPort generator;

    private UUID version;
    private UUID leccion;

    @BeforeEach
    void preparar() {
        jdbc.execute("TRUNCATE TABLE variantes_fuentes, sesiones_evaluacion, intentos_evaluacion, "
                + "variantes_actividad RESTART IDENTITY CASCADE");
        leccion = jdbc.queryForObject(
                "SELECT id FROM lecciones ORDER BY nivel_id, posicion LIMIT 1", UUID.class);
        version = jdbc.queryForObject(
                "SELECT id FROM versiones_leccion WHERE leccion_id = ?", UUID.class, leccion);
    }

    @Test
    void primeraGeneracionPersistaYLaSegundaReutilizaSinLlamarAlProveedor() throws Exception {
        when(generator.generate(any())).thenReturn(quiz(5, List.of(version)));

        var primera = service.obtener(ContextType.LECCION, GameType.QUIZ, leccion, List.of(version), 5);
        var segunda = service.obtener(ContextType.LECCION, GameType.QUIZ, leccion, List.of(version), 5);

        assertEquals(primera.id(), segunda.id());
        verify(generator, times(1)).generate(any());
        assertEquals(1, cuenta("variantes_actividad"));
        assertEquals(1, cuenta("variantes_fuentes"));

        String contenido = jdbc.queryForObject(
                "SELECT contenido::text FROM variantes_actividad WHERE id = ?", String.class, primera.id());
        String claves = jdbc.queryForObject(
                "SELECT claves_respuesta::text FROM variantes_actividad WHERE id = ?", String.class, primera.id());
        assertFalse(contenido.contains("correctIndex"));
        assertFalse(contenido.contains("answerKey"));
        assertTrue(claves.contains("answers"));
    }

    @Test
    void quizDeTresOpcionesPersistidoNoSeReutiliza() throws Exception {
        ObjectNode anterior = quizPublico(5);
        anterior.withArray("questions").forEach(pregunta ->
                ((ArrayNode) pregunta.path("options")).remove(3));
        UUID vieja = UUID.randomUUID();
        jdbc.update("INSERT INTO variantes_actividad(id, contexto_tipo, leccion_id, tipo_juego, "
                        + "contenido, claves_respuesta, version_esquema, validada, activa) "
                        + "VALUES (?, 'leccion', ?, 'quiz', CAST(? AS jsonb), CAST(? AS jsonb), 3, true, true)",
                vieja, leccion, anterior.toString(), respuestasQuiz(5).toString());
        jdbc.update("INSERT INTO variantes_fuentes(variante_id, version_leccion_id) VALUES (?, ?)", vieja, version);
        when(generator.generate(any())).thenReturn(quiz(5, List.of(version)));

        var nueva = service.obtener(ContextType.LECCION, GameType.QUIZ, leccion, List.of(version), 5);

        assertNotEquals(vieja, nueva.id());
        assertEquals(4, json.readTree(nueva.publicContentJson()).path("questions").get(0).path("options").size());
        verify(generator, times(1)).generate(any());
    }

    @Test
    void distribuyeRespuestasDelProveedorSinCambiarLaOpcionCorrecta() throws Exception {
        ObjectNode claves = json.createObjectNode();
        ArrayNode respuestas = claves.putArray("answers");
        for (int i = 0; i < 5; i++) respuestas.add(1);
        when(generator.generate(any())).thenReturn(new GenerationDraft(
                quizPublico(5).toString(), claves.toString(), List.of(version), 3, "modelo-falso"));

        var variante = service.obtener(ContextType.LECCION, GameType.QUIZ, leccion, List.of(version), 5);
        JsonNode preguntas = json.readTree(variante.publicContentJson()).path("questions");
        JsonNode orden = json.readTree(variante.answerKeyJson()).path("answers");
        HashSet<Integer> posiciones = new HashSet<>();
        for (int i = 0; i < 5; i++) {
            int correcta = orden.get(i).asInt();
            posiciones.add(correcta);
            assertEquals("Opción B", preguntas.get(i).path("options").get(correcta).path("text").asText());
            assertEquals(4, preguntas.get(i).path("options").size());
        }
        assertEquals(4, posiciones.size());
        assertFalse(variante.publicContentJson().contains("correctIndex"));
    }

    @Test
    void quizPersistidoConTodasLasRespuestasEnLaMismaLetraSeRegenera() throws Exception {
        ObjectNode claves = json.createObjectNode();
        ArrayNode respuestas = claves.putArray("answers");
        for (int i = 0; i < 5; i++) respuestas.add(1);
        UUID vieja = UUID.randomUUID();
        jdbc.update("INSERT INTO variantes_actividad(id, contexto_tipo, leccion_id, tipo_juego, "
                        + "contenido, claves_respuesta, version_esquema, validada, activa) "
                        + "VALUES (?, 'leccion', ?, 'quiz', CAST(? AS jsonb), CAST(? AS jsonb), 3, true, true)",
                vieja, leccion, quizPublico(5).toString(), claves.toString());
        jdbc.update("INSERT INTO variantes_fuentes(variante_id, version_leccion_id) VALUES (?, ?)", vieja, version);
        when(generator.generate(any())).thenReturn(quiz(5, List.of(version)));

        var nueva = service.obtener(ContextType.LECCION, GameType.QUIZ, leccion, List.of(version), 5);
        assertNotEquals(vieja, nueva.id());
        verify(generator, times(1)).generate(any());
    }

    @Test
    void proveedorCaidoDevuelve503YNuncaDescuentaEnergia() {
        when(generator.generate(any())).thenThrow(new GenerationException("timeout"));

        ApiException ex = assertThrows(ApiException.class,
                () -> service.obtener(ContextType.LECCION, GameType.QUIZ, leccion, List.of(version), 5));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ex.status());
        assertEquals("GENERATION_UNAVAILABLE", ex.code());
        assertEquals(0, cuenta("variantes_actividad"));
        assertEquals(0, cuenta("estado_energia"));
    }

    @Test
    void claveDeRespuestaEnElContenidoPublicoSeRechaza() {
        ObjectNode publico = quizPublico(5);
        publico.put("correctIndex", 0);
        when(generator.generate(any())).thenReturn(new GenerationDraft(publico.toString(),
                "{\"answers\":[0,1,0,1,0]}", List.of(version), 1, "modelo-falso"));

        ApiException ex = assertThrows(ApiException.class,
                () -> service.obtener(ContextType.LECCION, GameType.QUIZ, leccion, List.of(version), 5));
        assertEquals("GENERATION_UNAVAILABLE", ex.code());
        assertEquals(0, cuenta("variantes_actividad"));
    }

    @Test
    void palabrasNoSolublesSeRechazan() {
        ObjectNode publico = json.createObjectNode();
        ArrayNode palabras = publico.putArray("words");
        ObjectNode primera = palabras.addObject();
        primera.put("word", "ETICA");
        primera.put("hint", "Valor que guía decisiones");
        ObjectNode segunda = palabras.addObject();
        segunda.put("word", "ETICA");
        segunda.put("hint", "ETICA");
        when(generator.generate(any())).thenReturn(new GenerationDraft(publico.toString(),
                "{\"words\":[\"ETICA\",\"ETICA\"]}", List.of(version), 1, "modelo-falso"));

        ApiException ex = assertThrows(ApiException.class,
                () -> service.obtener(ContextType.REPASO, GameType.SOPA, null, List.of(version), 2));
        assertEquals("GENERATION_UNAVAILABLE", ex.code());
        assertEquals(0, cuenta("variantes_actividad"));
    }

    @Test
    void peticionAlProveedorNoContieneDatosPersonales() {
        when(generator.generate(any())).thenReturn(quiz(5, List.of(version)));
        service.obtener(ContextType.LECCION, GameType.QUIZ, leccion, List.of(version), 5);

        ArgumentCaptor<GenerationRequest> captor = ArgumentCaptor.forClass(GenerationRequest.class);
        verify(generator).generate(captor.capture());
        GenerationRequest peticion = captor.getValue();
        assertEquals(ContextType.LECCION, peticion.contextType());
        assertEquals(GameType.QUIZ, peticion.gameType());
        assertEquals(5, peticion.itemCount());
        assertEquals(List.of(version), peticion.contentVersionIds());
        assertNotEquals(0, peticion.approvedEducationalContent().size());
        for (String fragmento : peticion.approvedEducationalContent()) {
            assertFalse(fragmento.contains("@"));
            assertFalse(fragmento.contains("password"));
        }

        String serializado;
        try {
            serializado = json.writeValueAsString(peticion);
        } catch (Exception ex) {
            throw new AssertionError("No se pudo serializar la petición al proveedor", ex);
        }
        JsonNode cuerpo;
        try {
            cuerpo = json.readTree(serializado);
        } catch (Exception ex) {
            throw new AssertionError("No se pudo interpretar la petición serializada", ex);
        }
        java.util.Set<String> campos = new java.util.HashSet<>();
        cuerpo.fieldNames().forEachRemaining(campos::add);
        assertEquals(java.util.Set.of(
                "contextType", "gameType", "contentVersionIds", "approvedEducationalContent",
                "itemCount", "locale", "schemaVersion"), campos);
        for (String prohibido : new String[] {
                "email", "correo", "nombre", "name", "age", "edad", "userId", "usuario",
                "accessToken", "refreshToken", "password", "arco", "solicitud"
        }) {
            assertFalse(campos.contains(prohibido), "La petición al proveedor expone el campo: " + prohibido);
        }
        assertFalse(serializado.contains("@"), "La petición al proveedor contiene un correo");
    }

    private GenerationDraft quiz(int items, List<UUID> versiones) {
        return new GenerationDraft(quizPublico(items).toString(),
                respuestasQuiz(items).toString(), versiones, 3, "modelo-falso");
    }

    private ObjectNode quizPublico(int items) {
        ObjectNode publico = json.createObjectNode();
        ArrayNode preguntas = publico.putArray("questions");
        for (int i = 0; i < items; i++) {
            ObjectNode pregunta = preguntas.addObject();
            pregunta.put("id", "q" + i);
            pregunta.put("prompt", "Pregunta " + i);
            pregunta.put("explanation", "Basada en el contenido aprobado.");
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
        return publico;
    }

    private ObjectNode respuestasQuiz(int items) {
        ObjectNode claves = json.createObjectNode();
        ArrayNode respuestas = claves.putArray("answers");
        for (int i = 0; i < items; i++) {
            respuestas.add(i % 2);
        }
        return claves;
    }

    private long cuenta(String tabla) {
        return jdbc.queryForObject("SELECT count(*) FROM " + tabla, Long.class);
    }
}
