package com.eticadev.activities.port;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Generador determinista SOLO para el perfil local. Permite probar la API con Postman
 * sin Groq ni credenciales. Nunca se activa en tests (usan dobles) ni en produccion.
 */
@Component
@Profile("local")
public class LocalDemoActivityGenerator implements ActivityGenerationPort {

    private static final List<String> PALABRAS = List.of(
            "ETICA", "DATOS", "PRIVACIDAD", "SEGURIDAD", "LICENCIA", "ACCESO");

    private final ObjectMapper json;

    public LocalDemoActivityGenerator(ObjectMapper json) {
        this.json = json;
    }

    @Override
    public GenerationDraft generate(GenerationRequest request) {
        return switch (request.gameType()) {
            case QUIZ -> quiz(request);
            case SOPA -> sopa(request);
            case AHORCADO -> ahorcado(request);
        };
    }

    private GenerationDraft quiz(GenerationRequest request) {
        ObjectNode actividad = json.createObjectNode();
        actividad.put("type", "QUIZ");
        ArrayNode preguntas = actividad.putArray("questions");
        ObjectNode claves = json.createObjectNode();
        ArrayNode respuestas = claves.putArray("answers");
        for (int i = 0; i < request.itemCount(); i++) {
            ObjectNode pregunta = preguntas.addObject();
            pregunta.put("id", "q" + i);
            pregunta.put("prompt", "Pregunta de demostración " + (i + 1));
            ArrayNode opciones = pregunta.putArray("options");
            opciones.addObject().put("id", "a").put("text", "Opción A");
            opciones.addObject().put("id", "b").put("text", "Opción B");
            respuestas.add(i % 2);
        }
        return new GenerationDraft(actividad.toString(), conFuentes(claves, request),
                request.contentVersionIds(), 1, "demo-local");
    }

    private GenerationDraft sopa(GenerationRequest request) {
        ObjectNode actividad = json.createObjectNode();
        actividad.put("type", "WORD_SEARCH");
        ArrayNode palabras = actividad.putArray("words");
        ArrayNode objetivos = actividad.putArray("targetWords");
        for (int i = 0; i < request.itemCount(); i++) {
            String palabra = PALABRAS.get(i % PALABRAS.size());
            ObjectNode item = json.createObjectNode();
            item.put("id", "w" + i);
            item.put("word", palabra);
            item.put("label", palabra);
            item.put("hint", "Pista de demostración " + (i + 1));
            palabras.add(item);
            objetivos.add(item.deepCopy());
        }
        ArrayNode celdas = actividad.putArray("cells");
        for (int fila = 0; fila < 8; fila++) {
            ArrayNode filaNode = celdas.addArray();
            for (int col = 0; col < 8; col++) {
                filaNode.add(String.valueOf((char) ('A' + (fila + col) % 26)));
            }
        }
        actividad.put("requiredWords", request.itemCount());
        ObjectNode claves = json.createObjectNode();
        ArrayNode words = claves.putArray("words");
        for (int i = 0; i < request.itemCount(); i++) {
            words.addObject().put("word", PALABRAS.get(i % PALABRAS.size()));
        }
        return new GenerationDraft(actividad.toString(), conFuentes(claves, request),
                request.contentVersionIds(), 1, "demo-local");
    }

    private GenerationDraft ahorcado(GenerationRequest request) {
        ObjectNode actividad = json.createObjectNode();
        actividad.put("type", "HANGMAN");
        ArrayNode terminos = actividad.putArray("terms");
        ArrayNode puzzles = actividad.putArray("puzzles");
        ObjectNode claves = json.createObjectNode();
        ArrayNode words = claves.putArray("words");
        for (int i = 0; i < request.itemCount(); i++) {
            String palabra = PALABRAS.get(i % PALABRAS.size());
            ObjectNode termino = json.createObjectNode();
            termino.put("id", "h" + i);
            termino.put("term", palabra);
            termino.put("word", palabra);
            termino.put("hint", "Pista de demostración " + (i + 1));
            terminos.add(termino);
            ObjectNode puzzle = json.createObjectNode();
            puzzle.put("id", "h" + i);
            puzzle.put("hint", "Pista de demostración " + (i + 1));
            puzzle.put("wordLength", palabra.length());
            puzzle.put("maxMistakes", 5);
            puzzles.add(puzzle);
            words.addObject().put("word", palabra);
        }
        return new GenerationDraft(actividad.toString(), conFuentes(claves, request),
                request.contentVersionIds(), 1, "demo-local");
    }

    private String conFuentes(ObjectNode claves, GenerationRequest request) {
        ArrayNode fuentes = claves.putArray("sourceVersionIds");
        request.contentVersionIds().forEach(v -> fuentes.add(v.toString()));
        return claves.toString();
    }
}
