package com.eticadev.content.dto;

/** LearningRules del OpenAPI. Todas las reglas las gobierna el servidor. */
public record RulesResponse(
        int levels,
        int lessonsPerLevel,
        ScoringRule lessonAssessment,
        ScoringRule levelChallenge,
        ScoringRule reviewQuiz,
        ScoringRule reviewWordSearch,
        ScoringRule reviewHangman,
        EnergyRules energy,
        RewardRules rewards,
        String ruleVersion
) {

    public record ScoringRule(int totalItems, int minCorrect) {
    }

    public record EnergyRules(int max, int regenerateOneEverySeconds, int failureCost, int successCost,
                              int reviewCost, boolean requiresPositiveEnergyToStartAssessment) {
    }

    public record RewardRules(int lessonFirstPassXp, int challengeFirstPassXp, int reviewFirstWinXp,
                              String reviewUniquenessScope) {
    }
}
