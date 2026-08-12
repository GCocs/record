package com.skala.record.dto;

public record PushbulletConnectionStatusDto(
        boolean configured,
        String apiUrl,
        String message
) {
}
