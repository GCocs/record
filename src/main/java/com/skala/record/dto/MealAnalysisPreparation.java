package com.skala.record.dto;

import com.skala.record.entity.MealAnalysis;

public record MealAnalysisPreparation(
        MealAnalysis analysis,
        boolean shouldProcess
) {
}
