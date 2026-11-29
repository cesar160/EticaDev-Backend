package com.eticadev.content.dto;

import com.eticadev.content.dto.CatalogDtos.LevelSummary;
import com.eticadev.content.dto.CatalogDtos.LessonSummary;

import java.time.Instant;
import java.util.List;

/** DTOs de Home y sus agregados del OpenAPI v1. */
public final class HomeDtos {

    private HomeDtos() {
    }

    public record HomeUser(String name) {
    }

    public record XpSummary(int totalXp, int earnedBadgeCount, int lessonsCompleted) {
    }

    public record EnergyStatus(int current, int maximum, Instant nextRechargeAt,
                               int regenerateOneEverySeconds, Instant serverTime) {
    }

    public record Badge(String id, String name, String description, String iconKey, int position,
                        boolean earned, Instant earnedAt, String unlockCondition) {
    }

    public record HomeResponse(HomeUser user, XpSummary xp, EnergyStatus energy,
                               LevelSummary currentLevel, LessonSummary nextLesson,
                               List<Badge> recentBadges, int levelProgressPercent, Instant serverTime) {
    }
}
