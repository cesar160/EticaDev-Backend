package com.eticadev.games.dto;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** DTOs de juegos de repaso del OpenAPI v1. */
public final class GameDtos {

    private GameDtos() {
    }

    public record GameOptions(List<String> supportedTypes, boolean generalAvailable,
                              List<UUID> availableLevelIds, int energyCost, int firstWinXp) {
    }

    public record GameStartRequest(String gameType, String mode, UUID levelId) {
    }

    public record GameActionRequest(JsonNode action) {
    }

    public record GameProgress(int completedItems, int totalItems, Integer mistakesRemaining,
                               String currentItemId, List<String> guessedLetters, String revealedMask,
                                List<String> foundWordIds, java.util.Map<String, String> quizAnswers,
                                JsonNode foundSelections) {
    }

    public record GameResult(boolean success, int correctCount, int totalItems, int xpAwarded,
                             int energySpent, Instant finishedAt) {
    }

    public record GameSession(UUID id, String gameType, String mode, UUID levelId, String status,
                              JsonNode activity, GameProgress progress, GameResult result,
                              Instant startedAt, Instant expiresAt) {
    }

    public record GameSessionList(List<GameSession> items) {
    }
}
