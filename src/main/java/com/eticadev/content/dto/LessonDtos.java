package com.eticadev.content.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** DTOs de lección y secciones del OpenAPI v1. */
public final class LessonDtos {

    private LessonDtos() {
    }

    public record ContentVersion(UUID id, int number, Instant publishedAt) {
    }

    public record LessonSection(int position, String type, String title, String body, List<String> bullets) {
    }

    public record LessonDetail(UUID id, UUID levelId, String title, int position, String status,
                               Integer estimatedMinutes, ContentVersion version, List<LessonSection> sections,
                               boolean assessmentAvailable, String activityType) {
    }
}
