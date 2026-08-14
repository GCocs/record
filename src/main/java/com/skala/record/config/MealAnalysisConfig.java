package com.skala.record.config;

import com.openai.client.OpenAIClient;
import com.openai.client.okhttp.OpenAIOkHttpClient;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
@EnableConfigurationProperties({
        OpenAiProperties.class,
        MealImageProperties.class,
        MealAnalysisProperties.class
})
public class MealAnalysisConfig {

    @Bean(destroyMethod = "close")
    public OpenAIClient openAIClient(OpenAiProperties properties) {
        String apiKey = properties.isConfigured()
                ? properties.apiKey()
                : "not-configured";

        return OpenAIOkHttpClient.builder()
                .apiKey(apiKey)
                .timeout(Duration.ofSeconds(properties.timeoutSeconds()))
                .maxRetries(properties.maxRetries())
                .build();
    }
}
