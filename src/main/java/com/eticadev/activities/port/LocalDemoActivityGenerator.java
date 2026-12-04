package com.eticadev.activities.port;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Generador determinista SOLO para el perfil local. Permite probar la API sin Groq ni
 * credenciales. Nunca se activa en tests (usan dobles) ni en produccion.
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
            String afirmacion = primeraFrase(request, i);
            ObjectNode pregunta = preguntas.addObject();
            pregunta.put("id", "q" + i);
            pregunta.put("prompt", "Según el contenido oficial: " + afirmacion + " ¿Es correcta?");
            ArrayNode opciones = pregunta.putArray("options");
            opciones.addObject().put("id", "a").put("text", "Sí, corresponde al contenido oficial.");
            opciones.addObject().put("id", "b").put("text", "No, corresponde a otro tema.");
            opciones.addObject().put("id", "c").put("text", "No se menciona en el material.");
            respuestas.add(0);
        }
        return new GenerationDraft(actividad.toString(), conFuentes(claves, request),
                request.contentVersionIds(), request.schemaVersion(), "demo-local");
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
        var terms = PALABRAS.stream().limit(request.itemCount())
                .map(p -> new com.eticadev.ai.validation.GeneratedActivityValidator.ValidatedTerm(p, "Concepto de ética en TI"))
                .toList();
        var board = new com.eticadev.ai.generator.WordGameBuilder().buildWordSearch(terms);
        for (var fila : board.cells()) {
            ArrayNode filaNode = celdas.addArray();
            fila.forEach(filaNode::add);
        }
        actividad.put("requiredWords", request.itemCount());
        ObjectNode claves = json.createObjectNode();
        ArrayNode words = claves.putArray("words");
        for (int i = 0; i < request.itemCount(); i++) {
            words.addObject().put("word", PALABRAS.get(i % PALABRAS.size()));
        }
        return new GenerationDraft(actividad.toString(), conFuentes(claves, request),
                request.contentVersionIds(), request.schemaVersion(), "demo-local");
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
            puzzle.put("maxMistakes", 6);
            puzzles.add(puzzle);
            words.addObject().put("word", palabra);
        }
        return new GenerationDraft(actividad.toString(), conFuentes(claves, request),
                request.contentVersionIds(), request.schemaVersion(), "demo-local");
    }

    private String primeraFrase(GenerationRequest request, int indice) {
        List<String> fragmentos = request.approvedEducationalContent();
        if (fragmentos == null || fragmentos.isEmpty()) {
            return "el contenido educativo aprobado no está disponible";
        }
        String texto = fragmentos.get(indice % fragmentos.size());
        if (texto == null || texto.isBlank() || "null".equalsIgnoreCase(texto.trim())) {
            return "el contenido educativo aprobado no está disponible";
        }
        texto = texto.trim().replaceAll("\\s+", " ");
        int fin = texto.indexOf('.');
        if (fin > 0) {
            texto = texto.substring(0, fin + 1);
        }
        if (texto.length() > 180) {
            texto = texto.substring(0, 177).trim() + "...";
        }
        return texto;
    }

    private String conFuentes(ObjectNode claves, GenerationRequest request) {
        ArrayNode fuentes = claves.putArray("sourceVersionIds");
        request.contentVersionIds().forEach(v -> fuentes.add(v.toString()));
        return claves.toString();
    }
}
