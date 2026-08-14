package com.skala.record.dto;

import com.skala.record.entity.MealAnalysisStatus;
public record ValidatedMealAnalysis(
        MealAnalysisStatus status,
        MealAiAnalysisResult result,
        String message
) {
}
