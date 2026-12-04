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
@Profile("local | academic-demo")
public class LocalDemoActivityGenerator implements ActivityGenerationPort {

    private static final List<String> PALABRAS = List.of(
            "ETICA", "DATOS", "PRIVACIDAD", "SEGURIDAD", "LICENCIA", "ACCESO");
    private static final List<String> PREGUNTAS = List.of(
            "¿Qué idea se explica en esta lección?",
            "¿Qué afirmación está respaldada por el contenido educativo?",
            "¿Cuál de estas ideas coincide con lo aprendido?",
            "Según la lección, ¿qué afirmación puedes sostener?",
            "¿Qué conclusión se desprende del material de la lección?");
    private static final List<String> DISTRACTORES = List.of(
            "Compartir datos personales sin comprobar quién los recibirá.",
            "Elegir siempre la opción más rápida sin analizar sus consecuencias.",
            "Copiar recursos ajenos sin revisar su licencia.",
            "Tratar la privacidad como un detalle opcional del producto.",
            "Dejar la seguridad para después de publicar el software.",
            "Ignorar a las personas afectadas por una funcionalidad.",
            "Tomar decisiones técnicas sin documentar sus motivos.",
            "Suponer que una herramienta decide por sí sola qué es ético.",
            "Reutilizar información privada sin pedir autorización.");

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
            pregunta.put("prompt", PREGUNTAS.get(i % PREGUNTAS.size()));
            ArrayNode opciones = pregunta.putArray("options");
            int correcta = i % 4;
            int distractor = 0;
            for (int j = 0; j < 4; j++) {
                String texto = j == correcta
                        ? afirmacion
                        : DISTRACTORES.get((i * 3 + distractor++) % DISTRACTORES.size());
                opciones.addObject().put("id", String.valueOf((char) ('a' + j))).put("text", texto);
            }
            respuestas.add(correcta);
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
        return texto;
    }

    private String conFuentes(ObjectNode claves, GenerationRequest request) {
        ArrayNode fuentes = claves.putArray("sourceVersionIds");
        request.contentVersionIds().forEach(v -> fuentes.add(v.toString()));
        return claves.toString();
    }
}
