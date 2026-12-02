package com.eticadev.ai;

import com.eticadev.activities.port.ActivityGenerationPort.GameType;
import com.eticadev.ai.exception.AiGenerationException;
import com.eticadev.ai.validation.GeneratedActivityValidator;
import com.eticadev.ai.validation.GeneratedActivityValidator.ValidatedTerm;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GeneratedActivityValidatorTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final GeneratedActivityValidator validator = new GeneratedActivityValidator();

    @Test
    void apruebaQuizValidoDe5Preguntas() throws Exception {
        String json = """
                {
                  "questions": [
                    {"prompt": "P1?", "options": ["A1", "B1", "C1", "D1"], "correctIndex": 0, "explanation": "Exp 1"},
                    {"prompt": "P2?", "options": ["A2", "B2", "C2", "D2"], "correctIndex": 1, "explanation": "Exp 2"},
                    {"prompt": "P3?", "options": ["A3", "B3", "C3", "D3"], "correctIndex": 2, "explanation": "Exp 3"},
                    {"prompt": "P4?", "options": ["A4", "B4", "C4", "D4"], "correctIndex": 3, "explanation": "Exp 4"},
                    {"prompt": "P5?", "options": ["A5", "B5", "C5", "D5"], "correctIndex": 0, "explanation": "Exp 5"}
                  ]
                }
                """;
        JsonNode node = objectMapper.readTree(json);
        assertThatNoException().isThrownBy(() -> validator.validateQuiz(node, 5));
    }

    @Test
    void rechazaQuizConCantidadIncompleta() throws Exception {
        String json = """
                {
                  "questions": [
                    {"prompt": "P1?", "options": ["A", "B", "C", "D"], "correctIndex": 0, "explanation": "Exp"}
                  ]
                }
                """;
        JsonNode node = objectMapper.readTree(json);
        assertThatThrownBy(() -> validator.validateQuiz(node, 5))
                .isInstanceOf(AiGenerationException.class)
                .hasMessageContaining("Cantidad de reactivos inválida");
    }

    @Test
    void rechazaQuizConPreguntasDuplicadas() throws Exception {
        String json = """
                {
                  "questions": [
                    {"prompt": "¿Qué es ética?", "options": ["A", "B", "C", "D"], "correctIndex": 0, "explanation": "Exp 1"},
                    {"prompt": "  ¿qué es ética? ", "options": ["E", "F", "G", "H"], "correctIndex": 1, "explanation": "Exp 2"}
                  ]
                }
                """;
        JsonNode node = objectMapper.readTree(json);
        assertThatThrownBy(() -> validator.validateQuiz(node, 2))
                .isInstanceOf(AiGenerationException.class)
                .hasMessageContaining("duplicadas");
    }

    @Test
    void rechazaQuizConCorrectIndexFueraDeRango() throws Exception {
        String json = """
                {
                  "questions": [
                    {"prompt": "P1?", "options": ["A", "B", "C", "D"], "correctIndex": 4, "explanation": "Exp"}
                  ]
                }
                """;
        JsonNode node = objectMapper.readTree(json);
        assertThatThrownBy(() -> validator.validateQuiz(node, 1))
                .isInstanceOf(AiGenerationException.class)
                .hasMessageContaining("fuera de rango");
    }

    @Test
    void apruebaYNormalizaTerminosParaSopaYAhorcado() throws Exception {
        String json = """
                {
                  "terms": [
                    {"word": "ética", "hint": "Principios morales en tecnología"},
                    {"word": "datos", "hint": "Información tratada por sistemas"},
                    {"word": "privacidad", "hint": "Derecho a controlar información personal"},
                    {"word": "seguridad", "hint": "Protección ante accesos indebidos"},
                    {"word": "licencia", "hint": "Permiso legal de uso de software"},
                    {"word": "contraseña", "hint": "Clave secreta de autenticación"}
                  ]
                }
                """;
        JsonNode node = objectMapper.readTree(json);
        List<ValidatedTerm> terms = validator.validateTerms(node, 6, GameType.SOPA);

        assertThat(terms).hasSize(6);
        assertThat(terms.get(0).word()).isEqualTo("ETICA");
        assertThat(terms.get(5).word()).isEqualTo("CONTRASEÑA");
    }

    @Test
    void rechazaTerminoCuyaPistaRevelaLaPalabra() throws Exception {
        String json = """
                {
                  "terms": [
                    {"word": "privacidad", "hint": "La privacidad protege a las personas"}
                  ]
                }
                """;
        JsonNode node = objectMapper.readTree(json);
        assertThatThrownBy(() -> validator.validateTerms(node, 1, GameType.AHORCADO))
                .isInstanceOf(AiGenerationException.class)
                .hasMessageContaining("revela");
    }
}
