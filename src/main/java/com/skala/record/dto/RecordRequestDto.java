package com.skala.record.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDate;

@Getter @Setter
public class RecordRequestDto {
    private LocalDate recordDate;

    @NotNull(message = "몸무게를 입력해 주세요.")
    @Positive(message = "몸무게는 0보다 커야 합니다.")
    private Double weight;

    private Integer sleepCondition;
    private String mealAmount;
    private String activityLevel;
}
