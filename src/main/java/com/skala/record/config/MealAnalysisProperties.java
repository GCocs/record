package com.skala.record.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "meal-analysis")
public record MealAnalysisProperties(String localUserId) {
}
