package com.eticadev.ai.generator;

import com.eticadev.activities.port.ActivityGenerationPort;
import com.eticadev.activities.port.GenerationException;
import com.eticadev.ai.client.GroqClient;
import com.eticadev.ai.config.GroqProperties;
import com.eticadev.ai.exception.AiGenerationException;
import com.eticadev.ai.generator.WordGameBuilder.HangmanPuzzle;
import com.eticadev.ai.generator.WordGameBuilder.WordSearchBoard;
import com.eticadev.ai.prompt.PromptFactory;
import com.eticadev.ai.validation.GeneratedActivityValidator;
import com.eticadev.ai.validation.GeneratedActivityValidator.ValidatedTerm;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Adaptador real de ActivityGenerationPort respaldado por Groq.
 * Se activa como bean primario únicamente cuando GROQ_API_KEY está configurada;
 * en caso contrario convive sin conflicto con LocalDemoActivityGenerator y UnavailableActivityGenerator.
 */
@Service
@Primary
@ConditionalOnExpression("!'${groq.api-key:}'.isBlank()")
public class GroqActivityGenerator implements ActivityGenerationPort {

    private static final String[] OPTION_IDS = {"a", "b", "c", "d"};

    private final GroqClient groqClient;
    private final PromptFactory promptFactory;
    private final GeneratedActivityValidator validator;
    private final WordGameBuilder wordGameBuilder;
    private final GroqProperties properties;
    private final ObjectMapper objectMapper;

    public GroqActivityGenerator(
            GroqClient groqClient,
            PromptFactory promptFactory,
            GeneratedActivityValidator validator,
            WordGameBuilder wordGameBuilder,
            GroqProperties properties,
            ObjectMapper objectMapper
    ) {
        this.groqClient = groqClient;
        this.promptFactory = promptFactory;
        this.validator = validator;
        this.wordGameBuilder = wordGameBuilder;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    @Override
    public GenerationDraft generate(GenerationRequest request) {
        try {
            String systemPrompt = promptFactory.buildSystemPrompt(request);
            String userMessage = promptFactory.buildUserMessage(request);
            String schemaName = promptFactory.getSchemaName(request.gameType());
            JsonNode schema = promptFactory.getJsonSchema(request.gameType());

            JsonNode rawDraft = groqClient.sendChatCompletion(systemPrompt, userMessage, schemaName, schema);

            return switch (request.gameType()) {
                case QUIZ -> buildQuizDraft(rawDraft, request);
                case SOPA -> buildWordSearchDraft(rawDraft, request);
                case AHORCADO -> buildHangmanDraft(rawDraft, request);
            };
        } catch (AiGenerationException ex) {
            throw new GenerationException(ex.getMessage(), ex);
        } catch (RuntimeException ex) {
            throw new GenerationException("Error inesperado al generar actividad con Groq.", ex);
        }
    }

    private GenerationDraft buildQuizDraft(JsonNode rawDraft, GenerationRequest request) {
        validator.validateQuiz(rawDraft, request.itemCount());

        ObjectNode publicRoot = objectMapper.createObjectNode();
        publicRoot.put("type", "QUIZ");
        ArrayNode publicQuestions = publicRoot.putArray("questions");

        ObjectNode answerKeyRoot = objectMapper.createObjectNode();
        ArrayNode answers = answerKeyRoot.putArray("answers");
        ArrayNode explanations = answerKeyRoot.putArray("explanations");

        JsonNode draftQuestions = rawDraft.path("questions");
        for (int i = 0; i < draftQuestions.size(); i++) {
            JsonNode q = draftQuestions.get(i);

            ObjectNode publicQuestion = publicQuestions.addObject();
            publicQuestion.put("id", "q" + i);
            publicQuestion.put("prompt", q.path("prompt").asText().trim());

            ArrayNode publicOptions = publicQuestion.putArray("options");
            JsonNode draftOptions = q.path("options");
            for (int j = 0; j < draftOptions.size(); j++) {
                publicOptions.addObject()
                        .put("id", OPTION_IDS[j])
                        .put("text", draftOptions.get(j).asText().trim());
            }

            answers.add(q.path("correctIndex").asInt());
            explanations.add(q.path("explanation").asText().trim());
        }

        return new GenerationDraft(
                publicRoot.toString(),
                answerKeyRoot.toString(),
                request.contentVersionIds(),
                request.schemaVersion(),
                properties.model()
        );
    }

    private GenerationDraft buildWordSearchDraft(JsonNode rawDraft, GenerationRequest request) {
        List<ValidatedTerm> terms = validator.validateTerms(rawDraft, request.itemCount(), GameType.SOPA);
        WordSearchBoard board = wordGameBuilder.buildWordSearch(terms);

        ObjectNode publicRoot = objectMapper.createObjectNode();
        publicRoot.put("type", "WORD_SEARCH");
        ArrayNode wordsNode = publicRoot.putArray("words");
        ArrayNode targetWordsNode = publicRoot.putArray("targetWords");

        ObjectNode answerKeyRoot = objectMapper.createObjectNode();
        ArrayNode keyWords = answerKeyRoot.putArray("words");

        for (int i = 0; i < terms.size(); i++) {
            ValidatedTerm term = terms.get(i);
            ObjectNode item = objectMapper.createObjectNode();
            item.put("id", "w" + i);
            item.put("word", term.word());
            item.put("label", term.word());
            item.put("hint", term.hint());

            wordsNode.add(item);
            targetWordsNode.add(item.deepCopy());
            keyWords.addObject().put("word", term.word());
        }

        ArrayNode cellsNode = publicRoot.putArray("cells");
        for (List<String> row : board.cells()) {
            ArrayNode rowNode = cellsNode.addArray();
            row.forEach(rowNode::add);
        }
        publicRoot.put("requiredWords", request.itemCount());

        return new GenerationDraft(
                publicRoot.toString(),
                answerKeyRoot.toString(),
                request.contentVersionIds(),
                request.schemaVersion(),
                properties.model()
        );
    }

    private GenerationDraft buildHangmanDraft(JsonNode rawDraft, GenerationRequest request) {
        List<ValidatedTerm> terms = validator.validateTerms(rawDraft, request.itemCount(), GameType.AHORCADO);
        List<HangmanPuzzle> puzzles = wordGameBuilder.buildHangmanPuzzles(terms);

        ObjectNode publicRoot = objectMapper.createObjectNode();
        publicRoot.put("type", "HANGMAN");
        ArrayNode termsNode = publicRoot.putArray("terms");
        ArrayNode puzzlesNode = publicRoot.putArray("puzzles");

        ObjectNode answerKeyRoot = objectMapper.createObjectNode();
        ArrayNode keyWords = answerKeyRoot.putArray("words");

        for (int i = 0; i < terms.size(); i++) {
            ValidatedTerm term = terms.get(i);
            HangmanPuzzle puzzle = puzzles.get(i);

            ObjectNode termNode = termsNode.addObject();
            termNode.put("id", puzzle.id());
            termNode.put("term", term.word());
            termNode.put("word", term.word());
            termNode.put("hint", term.hint());

            ObjectNode puzzleNode = puzzlesNode.addObject();
            puzzleNode.put("id", puzzle.id());
            puzzleNode.put("hint", puzzle.hint());
            puzzleNode.put("wordLength", puzzle.wordLength());
            puzzleNode.put("maxMistakes", puzzle.maxMistakes());

            keyWords.addObject().put("word", term.word());
        }

        return new GenerationDraft(
                publicRoot.toString(),
                answerKeyRoot.toString(),
                request.contentVersionIds(),
                request.schemaVersion(),
                properties.model()
        );
    }
}
