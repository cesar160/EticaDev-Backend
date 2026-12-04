package com.eticadev.evaluations.dto;

import com.eticadev.content.dto.HomeDtos.EnergyStatus;
import com.eticadev.content.dto.LessonDtos.ContentVersion;
import com.fasterxml.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** DTOs del contrato v1 para evaluaciones. */
public final class EvaluationDtos {

    private EvaluationDtos() {
    }

    public record ActivityScope(String kind, UUID resourceId) {
    }

    public record AssessmentSession(String assessmentToken, UUID variantId, ActivityScope scope,
                                    List<ContentVersion> sourceVersions, JsonNode activity,
                                    int totalItems, int minCorrect, int firstPassXp,
                                    int energyRequired, Instant expiresAt) {
    }

    public record AssessmentSubmission(String assessmentToken, List<JsonNode> answers) {
    }

    public record HangmanRevealRequest(String assessmentToken, String itemId, List<String> guessedLetters) {
    }

    public record HangmanReveal(String itemId, String revealedMask, int mistakesRemaining,
                                boolean finished, boolean won) {
    }

    public record BadgeAward(String id, String name) {
    }

    public record AssessmentResult(UUID attemptId, ActivityScope scope, boolean passed, int correctCount,
                                   int totalItems, int minimumRequired, int energySpent, int xpAwarded,
                                   List<BadgeAward> newBadges, boolean nextLessonUnlocked,
                                   boolean nextLevelUnlocked, EnergyStatus energy, Instant evaluatedAt) {
    }

    public record AttemptSummary(UUID id, ActivityScope scope, boolean passed, int correctCount,
                                 int totalItems, Instant createdAt, int energySpent, int xpAwarded) {
    }

    public record AttemptList(List<AttemptSummary> items, String nextCursor) {
    }
}
