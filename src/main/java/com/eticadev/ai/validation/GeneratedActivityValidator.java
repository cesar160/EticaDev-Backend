package com.eticadev.ai.validation;

import com.eticadev.ai.exception.AiGenerationException;
import com.eticadev.activities.port.ActivityGenerationPort.GameType;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Validador estructural y semántico para borradores devueltos por Groq.
 * Rechaza respuestas incompletas, duplicadas, ambiguas o con pistas que revelan la solución.
 */
@Component
public class GeneratedActivityValidator {

    private static final int MIN_WORD_LENGTH = 3;
    private static final int MAX_WORD_LENGTH_SOPA = 12;
    private static final int MAX_WORD_LENGTH_AHORCADO = 16;

    public record ValidatedTerm(String word, String hint) {
    }

    public void validateQuiz(JsonNode draftNode, int expectedCount) {
        if (draftNode == null || !draftNode.isObject()) {
            throw new AiGenerationException("El borrador de quiz no es un objeto JSON válido.");
        }
        JsonNode questions = draftNode.path("questions");
        if (!questions.isArray() || questions.size() != expectedCount) {
            throw new AiGenerationException(String.format(
                    "Cantidad de reactivos inválida. Esperados: %d, Recibidos: %d",
                    expectedCount, questions.size()
            ));
        }

        Set<String> seenPrompts = new HashSet<>();

        for (int i = 0; i < questions.size(); i++) {
            JsonNode q = questions.get(i);
            String prompt = q.path("prompt").asText("").trim();
            if (prompt.isEmpty()) {
                throw new AiGenerationException("Pregunta vacía en posición " + i);
            }
            if (!seenPrompts.add(normalizeForComparison(prompt))) {
                throw new AiGenerationException("Se detectaron preguntas duplicadas en el borrador.");
            }

            JsonNode options = q.path("options");
            if (!options.isArray() || options.size() != 4) {
                throw new AiGenerationException("Cada pregunta debe tener exactamente 4 opciones.");
            }

            Set<String> seenOptions = new HashSet<>();
            for (JsonNode option : options) {
                String optionText = option.asText("").trim();
                if (optionText.isEmpty()) {
                    throw new AiGenerationException("Se detectó una opción vacía en la pregunta " + i);
                }
                if (!seenOptions.add(normalizeForComparison(optionText))) {
                    throw new AiGenerationException("Se detectaron opciones duplicadas en la pregunta " + i);
                }
            }

            JsonNode correctNode = q.path("correctIndex");
            if (!correctNode.isInt()) {
                throw new AiGenerationException("correctIndex inválido en la pregunta " + i);
            }
            int correctIndex = correctNode.asInt();
            if (correctIndex < 0 || correctIndex > 3) {
                throw new AiGenerationException("correctIndex fuera de rango (0..3) en la pregunta " + i);
            }

            String explanation = q.path("explanation").asText("").trim();
            if (explanation.isEmpty()) {
                throw new AiGenerationException("Falta explicación fundamentada en la pregunta " + i);
            }
        }
    }

    public List<ValidatedTerm> validateTerms(JsonNode draftNode, int expectedCount, GameType gameType) {
        if (draftNode == null || !draftNode.isObject()) {
            throw new AiGenerationException("El borrador de términos no es un objeto JSON válido.");
        }
        JsonNode termsNode = draftNode.path("terms");
        if (!termsNode.isArray() || termsNode.size() != expectedCount) {
            throw new AiGenerationException(String.format(
                    "Cantidad de términos inválida. Esperados: %d, Recibidos: %d",
                    expectedCount, termsNode.size()
            ));
        }

        int maxLen = (gameType == GameType.SOPA) ? MAX_WORD_LENGTH_SOPA : MAX_WORD_LENGTH_AHORCADO;
        Set<String> seenWords = new HashSet<>();
        List<ValidatedTerm> validated = new ArrayList<>();

        for (int i = 0; i < termsNode.size(); i++) {
            JsonNode item = termsNode.get(i);
            String rawWord = item.path("word").asText("").trim();
            String hint = item.path("hint").asText("").trim();

            String normalizedWord = normalizeGameWord(rawWord);
            if (normalizedWord.length() < MIN_WORD_LENGTH || normalizedWord.length() > maxLen) {
                throw new AiGenerationException(
                        "Longitud de palabra inválida para " + gameType + ": " + normalizedWord.length()
                );
            }
            if (!normalizedWord.matches("^[A-ZÑ]+$")) {
                throw new AiGenerationException("Palabra con caracteres inválidos para juego: " + rawWord);
            }
            if (!seenWords.add(normalizedWord)) {
                throw new AiGenerationException("Se detectaron palabras duplicadas: " + normalizedWord);
            }

            if (hint.length() < 5) {
                throw new AiGenerationException("Pista demasiado corta o vacía para la palabra " + i);
            }
            String normalizedHint = normalizeGameWord(hint);
            if (normalizedHint.contains(normalizedWord)) {
                throw new AiGenerationException("La pista revela literalmente la palabra objetivo.");
            }

            validated.add(new ValidatedTerm(normalizedWord, hint));
        }

        return validated;
    }

    public static String normalizeGameWord(String input) {
        if (input == null) {
            return "";
        }
        String upper = input.trim().toUpperCase(Locale.ROOT);
        // Preservar Ñ antes de descomponer acentos
        String withPlaceholder = upper.replace("Ñ", "__ENIE__");
        String decomposed = Normalizer.normalize(withPlaceholder, Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
        return decomposed
                .replace("__ENIE__", "Ñ")
                .replaceAll("[^A-ZÑ]", "");
    }

    private String normalizeForComparison(String text) {
        return text.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }
}
