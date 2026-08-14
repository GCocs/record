package com.skala.record.dto;

public record MealVisionAnalysis(
        MealAiAnalysisResult result,
        String providerResponseId,
        long inputTokens,
        long outputTokens,
        long cachedInputTokens,
        long latencyMs
) {
}
