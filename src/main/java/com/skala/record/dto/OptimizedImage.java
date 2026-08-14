package com.skala.record.dto;

public record OptimizedImage(
        byte[] bytes,
        String mimeType,
        int width,
        int height,
        long sizeBytes,
        String sha256
) {
}
