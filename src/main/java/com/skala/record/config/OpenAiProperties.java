package com.skala.record.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "openai")
public record OpenAiProperties(
        String apiKey,
        String model,
        String reasoningEffort,
        String imageDetail,
        long maxOutputTokens,
        long timeoutSeconds,
        int maxRetries,
        boolean store,
        String promptVersion
) {
    public boolean isConfigured() {
        return apiKey != null && !apiKey.isBlank();
    }
}
