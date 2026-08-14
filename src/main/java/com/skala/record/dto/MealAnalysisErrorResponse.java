package com.skala.record.dto;

import java.time.OffsetDateTime;

public record MealAnalysisErrorResponse(
        String code,
        String message,
        OffsetDateTime timestamp
) {
    public MealAnalysisErrorResponse(String code, String message) {
        this(code, message, OffsetDateTime.now());
    }
}
