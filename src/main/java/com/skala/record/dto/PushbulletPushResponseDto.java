package com.skala.record.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record PushbulletPushResponseDto(
        String iden,
        String type,
        String title,
        String body
) {
}
