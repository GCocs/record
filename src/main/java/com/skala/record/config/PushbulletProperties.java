package com.skala.record.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "pushbullet")
public record PushbulletProperties(
        String accessToken,
        String apiUrl,
        String reminderTitle,
        String reminderBody
) {
}
