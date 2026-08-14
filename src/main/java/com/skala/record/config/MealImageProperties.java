package com.skala.record.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.nio.file.Path;

@ConfigurationProperties(prefix = "meal-image")
public record MealImageProperties(
        long maxUploadBytes,
        long maxPixelCount,
        int minShortSide,
        int targetLongSide,
        float jpegQuality,
        long optimizedMaxBytes,
        Path storageDirectory
) {
}
