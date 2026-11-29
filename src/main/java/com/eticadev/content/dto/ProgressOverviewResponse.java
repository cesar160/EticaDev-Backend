package com.eticadev.content.dto;

import com.eticadev.content.dto.CatalogDtos.LevelSummary;

import java.time.Instant;
import java.util.List;

/** ProgressOverview del OpenAPI v1. */
public record ProgressOverviewResponse(int completedLessons, int totalLessons, int completedLevels,
                                       int totalLevels, List<LevelSummary> levels,
                                       Instant lastCompletedLessonAt) {
}
