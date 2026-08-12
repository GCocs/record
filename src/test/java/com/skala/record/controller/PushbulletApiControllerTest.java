package com.skala.record.controller;

import com.skala.record.dto.PushbulletConnectionStatusDto;
import com.skala.record.dto.PushbulletTestRequestDto;
import com.skala.record.service.PushbulletService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PushbulletApiControllerTest {

    @Mock
    private PushbulletService pushbulletService;

    private PushbulletApiController controller;

    @BeforeEach
    void setUp() {
        controller = new PushbulletApiController(
                pushbulletService
        );
    }

    @Test
    void returnsPushIdAfterSuccessfulTestPush() {
        when(pushbulletService.sendTestPush(
                "테스트 제목",
                "테스트 내용"
        )).thenReturn("push-id");

        ResponseEntity<Map<String, String>> response =
                controller.sendTestPush(
                        new PushbulletTestRequestDto(
                                "테스트 제목",
                                "테스트 내용"
                        )
                );

        assertThat(response.getStatusCode())
                .isEqualTo(HttpStatus.OK);
        assertThat(response.getBody())
                .containsEntry("status", "success")
                .containsEntry("pushId", "push-id");
    }

    @Test
    void usesDefaultsWhenRequestBodyIsMissing() {
        when(pushbulletService.sendTestPush(
                "식단 기록 알림 테스트",
                "Pushbullet 푸시 알림이 정상적으로 연결되었습니다."
        )).thenReturn("default-push-id");

        controller.sendTestPush(null);

        verify(pushbulletService).sendTestPush(
                "식단 기록 알림 테스트",
                "Pushbullet 푸시 알림이 정상적으로 연결되었습니다."
        );
    }

    @Test
    void returnsBadGatewayWhenPushbulletApiFails() {
        when(pushbulletService.sendTestPush(
                "테스트 제목",
                "테스트 내용"
        )).thenThrow(new IllegalStateException("API 호출 실패"));

        ResponseEntity<Map<String, String>> response =
                controller.sendTestPush(
                        new PushbulletTestRequestDto(
                                "테스트 제목",
                                "테스트 내용"
                        )
                );

        assertThat(response.getStatusCode())
                .isEqualTo(HttpStatus.BAD_GATEWAY);
        assertThat(response.getBody())
                .containsEntry("status", "error")
                .containsEntry("message", "API 호출 실패");
    }

    @Test
    void returnsConfigurationStatus() {
        PushbulletConnectionStatusDto status =
                new PushbulletConnectionStatusDto(
                        true,
                        "https://api.pushbullet.com/v2/pushes",
                        "설정 완료"
                );
        when(pushbulletService.getConnectionStatus())
                .thenReturn(status);

        assertThat(controller.getStatus().getBody())
                .isEqualTo(status);
    }
}
