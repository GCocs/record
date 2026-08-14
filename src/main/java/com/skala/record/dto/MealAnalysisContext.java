package com.skala.record.dto;

import com.skala.record.entity.DietGoal;
import com.skala.record.entity.MealType;

import java.time.OffsetDateTime;

public record MealAnalysisContext(
        MealType mealType,
        OffsetDateTime eatenAt,
        DietGoal goal,
        String memo,
        String safetyIdentifier
) {
}
