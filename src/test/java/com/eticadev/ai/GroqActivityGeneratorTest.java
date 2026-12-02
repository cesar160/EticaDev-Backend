package com.eticadev.ai;

import com.eticadev.activities.port.ActivityGenerationPort.ContextType;
import com.eticadev.activities.port.ActivityGenerationPort.GameType;
import com.eticadev.activities.port.ActivityGenerationPort.GenerationDraft;
import com.eticadev.activities.port.ActivityGenerationPort.GenerationRequest;
import com.eticadev.activities.port.GenerationException;
import com.eticadev.ai.client.GroqClient;
import com.eticadev.ai.config.GroqProperties;
import com.eticadev.ai.exception.AiGenerationException;
import com.eticadev.ai.generator.GroqActivityGenerator;
import com.eticadev.ai.generator.WordGameBuilder;
import com.eticadev.ai.prompt.PromptFactory;
import com.eticadev.ai.validation.GeneratedActivityValidator;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GroqActivityGeneratorTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Mock
    private GroqClient groqClient;

    private GroqActivityGenerator generator;

    @BeforeEach
    void setUp() {
        PromptFactory promptFactory = new PromptFactory(objectMapper);
        GeneratedActivityValidator validator = new GeneratedActivityValidator();
        WordGameBuilder wordGameBuilder = new WordGameBuilder();
        GroqProperties properties = new GroqProperties(
                "test-key", "https://api.groq.com/openai/v1", "openai/gpt-oss-20b", 15, 2
        );
        generator = new GroqActivityGenerator(
                groqClient, promptFactory, validator, wordGameBuilder, properties, objectMapper
        );
    }

    @Test
    void generaQuizConVistaPublicaLimpiaYClavePrivada() throws Exception {
        UUID versionId = UUID.randomUUID();
        String draftJson = """
                {
                  "questions": [
                    {"prompt": "P1?", "options": ["A1", "B1", "C1", "D1"], "correctIndex": 1, "explanation": "E1"},
                    {"prompt": "P2?", "options": ["A2", "B2", "C2", "D2"], "correctIndex": 0, "explanation": "E2"},
                    {"prompt": "P3?", "options": ["A3", "B3", "C3", "D3"], "correctIndex": 2, "explanation": "E3"},
                    {"prompt": "P4?", "options": ["A4", "B4", "C4", "D4"], "correctIndex": 3, "explanation": "E4"},
                    {"prompt": "P5?", "options": ["A5", "B5", "C5", "D5"], "correctIndex": 1, "explanation": "E5"}
                  ]
                }
                """;
        when(groqClient.sendChatCompletion(anyString(), anyString(), anyString(), any(JsonNode.class)))
                .thenReturn(objectMapper.readTree(draftJson));

        GenerationRequest request = new GenerationRequest(
                ContextType.LECCION, GameType.QUIZ, List.of(versionId),
                List.of("Texto educativo oficial sobre minimización de datos."), 5, "es-MX", 1
        );

        GenerationDraft draft = generator.generate(request);

        assertThat(draft.publicContentJson()).doesNotContain("correctIndex", "answerKey", "explanation");
        JsonNode publicNode = objectMapper.readTree(draft.publicContentJson());
        JsonNode keyNode = objectMapper.readTree(draft.answerKeyJson());

        assertThat(publicNode.path("type").asText()).isEqualTo("QUIZ");
        assertThat(publicNode.path("questions")).hasSize(5);
        assertThat(publicNode.path("questions").get(0).path("options")).hasSize(4);
        assertThat(keyNode.path("answers")).hasSize(5);
        assertThat(keyNode.path("answers").get(0).asInt()).isEqualTo(1);
        assertThat(draft.sourceVersionIds()).containsExactly(versionId);
        assertThat(draft.schemaVersion()).isEqualTo(1);
    }

    @Test
    void generaSopaDeLetrasConCuadriculaSoluble() throws Exception {
        UUID versionId = UUID.randomUUID();
        String draftJson = """
                {
                  "terms": [
                    {"word": "ética", "hint": "Principios morales en el desarrollo"},
                    {"word": "datos", "hint": "Registros digitales procesados"},
                    {"word": "privacidad", "hint": "Control sobre información personal"},
                    {"word": "seguridad", "hint": "Medidas contra accesos no autorizados"},
                    {"word": "licencia", "hint": "Autorización legal de uso"},
                    {"word": "acceso", "hint": "Permiso de entrada a un sistema"}
                  ]
                }
                """;
        when(groqClient.sendChatCompletion(anyString(), anyString(), anyString(), any(JsonNode.class)))
                .thenReturn(objectMapper.readTree(draftJson));

        GenerationRequest request = new GenerationRequest(
                ContextType.REPASO, GameType.SOPA, List.of(versionId),
                List.of("Contenido oficial de privacidad y seguridad."), 6, "es-MX", 1
        );

        GenerationDraft draft = generator.generate(request);
        JsonNode publicNode = objectMapper.readTree(draft.publicContentJson());
        JsonNode keyNode = objectMapper.readTree(draft.answerKeyJson());

        assertThat(publicNode.path("type").asText()).isEqualTo("WORD_SEARCH");
        assertThat(publicNode.path("words")).hasSize(6);
        assertThat(publicNode.path("targetWords")).hasSize(6);
        assertThat(publicNode.path("cells").isArray()).isTrue();
        assertThat(publicNode.path("requiredWords").asInt()).isEqualTo(6);
        assertThat(keyNode.path("words")).hasSize(6);
    }

    @Test
    void generaAhorcadoConPuzzlesSinExponerSolucionesEnVistaPublica() throws Exception {
        UUID versionId = UUID.randomUUID();
        String draftJson = """
                {
                  "terms": [
                    {"word": "ética", "hint": "Disciplina sobre el bien actuar profesional"},
                    {"word": "datos", "hint": "Elementos básicos de información"},
                    {"word": "seguridad", "hint": "Protección integral de activos"},
                    {"word": "licencia", "hint": "Contrato que regula uso de código"},
                    {"word": "acceso", "hint": "Ingreso autorizado a recursos"}
                  ]
                }
                """;
        when(groqClient.sendChatCompletion(anyString(), anyString(), anyString(), any(JsonNode.class)))
                .thenReturn(objectMapper.readTree(draftJson));

        GenerationRequest request = new GenerationRequest(
                ContextType.REPASO, GameType.AHORCADO, List.of(versionId),
                List.of("Contenido oficial de ética en TI."), 5, "es-MX", 1
        );

        GenerationDraft draft = generator.generate(request);
        JsonNode publicNode = objectMapper.readTree(draft.publicContentJson());
        JsonNode keyNode = objectMapper.readTree(draft.answerKeyJson());

        assertThat(publicNode.path("type").asText()).isEqualTo("HANGMAN");
        assertThat(publicNode.path("puzzles")).hasSize(5);
        assertThat(publicNode.path("puzzles").get(0).path("wordLength").asInt()).isEqualTo(5);
        assertThat(publicNode.path("puzzles").get(0).path("maxMistakes").asInt()).isEqualTo(5);
        assertThat(keyNode.path("words")).hasSize(5);
    }

    @Test
    void envuelveAiGenerationExceptionEnGenerationExceptionDelPuerto() {
        when(groqClient.sendChatCompletion(anyString(), anyString(), anyString(), any(JsonNode.class)))
                .thenThrow(new AiGenerationException("Timeout con Groq"));

        GenerationRequest request = new GenerationRequest(
                ContextType.LECCION, GameType.QUIZ, List.of(UUID.randomUUID()),
                List.of("Contenido"), 5, "es-MX", 1
        );

        assertThatThrownBy(() -> generator.generate(request))
                .isInstanceOf(GenerationException.class)
                .hasMessageContaining("Timeout con Groq");
    }
}
