package com.eticadev.content.dto;

import java.util.List;
import java.util.UUID;

/** DTOs de niveles y lecciones del OpenAPI v1. */
public final class CatalogDtos {

    private CatalogDtos() {
    }

    public record LevelSummary(UUID id, int order, String title, String description, String status,
                               int completedLessons, int totalLessons, int completionPercent) {
    }

    public record LessonSummary(UUID id, UUID levelId, int position, String title, String status,
                                int estimatedMinutes, String activityType, int firstPassXp) {
    }

    public record ChallengeSummary(boolean available, boolean completed, int totalQuestions, int minCorrect,
                                   int firstPassXp, String rewardBadgeId) {
    }

    public record LevelDetail(LevelSummary level, List<LessonSummary> lessons, ChallengeSummary challenge) {
    }

    public record LevelList(List<LevelSummary> items) {
    }
}
