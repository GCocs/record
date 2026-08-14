package com.skala.record.dto;

import com.skala.record.entity.DietGoal;
import com.skala.record.entity.MealType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;

public record MealAnalysisRequest(
        @NotNull(message = "식사 유형을 선택해 주세요.")
        MealType mealType,

        @NotNull(message = "식사 시각을 입력해 주세요.")
        OffsetDateTime eatenAt,

        @NotNull(message = "식단 목표를 선택해 주세요.")
        DietGoal goal,

        @Size(max = 500, message = "메모는 500자 이하로 입력해 주세요.")
        String memo
) {
}
