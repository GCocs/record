package com.skala.record.dto;

import lombok.Getter;
import lombok.Setter;
import java.time.LocalDate;

@Getter @Setter
public class RecordRequestDto {
    private LocalDate recordDate;
    private Double weight;
    private Integer sleepCondition;
    private String mealAmount;
    private String activityLevel;
}