package com.skala.record.dto;

public record PushbulletPushRequestDto(
        String type,
        String title,
        String body
) {

    public static PushbulletPushRequestDto note(
            String title,
            String body
    ) {
        return new PushbulletPushRequestDto("note", title, body);
    }
}
