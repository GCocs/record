package com.skala.record.dto;

import com.skala.record.entity.MealAnalysisStatus;
import com.skala.record.entity.MealType;

import java.time.OffsetDateTime;
import java.util.UUID;

public record MealAnalysisHistoryResponse(
        UUID analysisId,
        MealAnalysisStatus status,
        MealType mealType,
        OffsetDateTime eatenAt,
        String imageUrl,
        Double totalCaloriesMin,
        Double totalCaloriesMax,
        Integer balanceScore,
        Double overallConfidence,
        OffsetDateTime createdAt
) {
}
