package com.skala.record.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.skala.record.entity.MealAnalysisStatus;
import com.skala.record.entity.MealType;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record MealAnalysisResponse(
        UUID analysisId,
        MealAnalysisStatus status,
        MealType mealType,
        OffsetDateTime eatenAt,
        String imageUrl,
        ImageQuality imageQuality,
        List<FoodItemResult> foods,
        NutritionEstimate totalNutrition,
        DietEvaluation evaluation,
        Double overallConfidence,
        Boolean needsUserConfirmation,
        List<String> confirmationQuestions,
        List<String> globalUncertainties,
        String message,
        String disclaimer
) {
}
