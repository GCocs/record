package com.skala.record.service;

import com.skala.record.config.PushbulletProperties;
import com.skala.record.dto.PushbulletConnectionStatusDto;
import com.skala.record.dto.PushbulletPushRequestDto;
import com.skala.record.dto.PushbulletPushResponseDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PushbulletServiceTest {

    private static final String API_URL =
            "https://api.pushbullet.com/v2/pushes";

    @Mock
    private RestTemplate restTemplate;

    private PushbulletService pushbulletService;

    @BeforeEach
    void setUp() {
        PushbulletProperties properties = new PushbulletProperties(
                "test-access-token",
                API_URL,
                "오늘의 식단 기록 알림",
                "오늘 식단을 기록해 주세요."
        );
        pushbulletService = new PushbulletService(
                properties,
                restTemplate
        );
    }

    @Test
    void sendsNotePushWithAccessTokenAndJsonBody() {
        when(restTemplate.postForEntity(
                eq(API_URL),
                any(HttpEntity.class),
                eq(PushbulletPushResponseDto.class)
        )).thenReturn(ResponseEntity.ok(
                new PushbulletPushResponseDto(
                        "push-id",
                        "note",
                        "테스트 제목",
                        "테스트 내용"
                )
        ));

        String pushId = pushbulletService.sendTestPush(
                " 테스트 제목 ",
                " 테스트 내용 "
        );

        assertThat(pushId).isEqualTo("push-id");

        ArgumentCaptor<HttpEntity> requestCaptor =
                ArgumentCaptor.forClass(HttpEntity.class);
        verify(restTemplate).postForEntity(
                eq(API_URL),
                requestCaptor.capture(),
                eq(PushbulletPushResponseDto.class)
        );

        HttpEntity<?> request = requestCaptor.getValue();
        assertThat(request.getHeaders().getFirst("Access-Token"))
                .isEqualTo("test-access-token");
        assertThat(request.getHeaders().getContentType())
                .isEqualTo(MediaType.APPLICATION_JSON);

        PushbulletPushRequestDto push =
                (PushbulletPushRequestDto) request.getBody();
        assertThat(push).isEqualTo(
                new PushbulletPushRequestDto(
                        "note",
                        "테스트 제목",
                        "테스트 내용"
                )
        );
    }

    @Test
    void sendsConfiguredReminderPush() {
        when(restTemplate.postForEntity(
                eq(API_URL),
                any(HttpEntity.class),
                eq(PushbulletPushResponseDto.class)
        )).thenReturn(ResponseEntity.ok(
                new PushbulletPushResponseDto(
                        "reminder-id",
                        "note",
                        null,
                        null
                )
        ));

        String pushId = pushbulletService.sendReminderPush();

        assertThat(pushId).isEqualTo("reminder-id");

        ArgumentCaptor<HttpEntity> requestCaptor =
                ArgumentCaptor.forClass(HttpEntity.class);
        verify(restTemplate).postForEntity(
                eq(API_URL),
                requestCaptor.capture(),
                eq(PushbulletPushResponseDto.class)
        );
        PushbulletPushRequestDto push =
                (PushbulletPushRequestDto) requestCaptor
                        .getValue()
                        .getBody();
        assertThat(push.title())
                .isEqualTo("오늘의 식단 기록 알림");
        assertThat(push.body())
                .isEqualTo("오늘 식단을 기록해 주세요.");
    }

    @Test
    void reportsConfiguredStatusWithoutExposingToken() {
        PushbulletConnectionStatusDto status =
                pushbulletService.getConnectionStatus();

        assertThat(status.configured()).isTrue();
        assertThat(status.apiUrl()).isEqualTo(API_URL);
        assertThat(status.message()).doesNotContain(
                "test-access-token"
        );
    }

    @Test
    void rejectsBlankPushBodyBeforeCallingApi() {
        assertThatThrownBy(() ->
                pushbulletService.sendTestPush("제목", " ")
        )
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("내용");

        verify(restTemplate, never()).postForEntity(
                any(String.class),
                any(HttpEntity.class),
                eq(PushbulletPushResponseDto.class)
        );
    }

    @Test
    void rejectsMissingAccessTokenBeforeCallingApi() {
        PushbulletService unconfiguredService =
                new PushbulletService(
                        new PushbulletProperties(
                                " ",
                                API_URL,
                                "제목",
                                "내용"
                        ),
                        restTemplate
                );

        assertThatThrownBy(unconfiguredService::sendReminderPush)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(
                        "PUSHBULLET_ACCESS_TOKEN"
                );

        verify(restTemplate, never()).postForEntity(
                any(String.class),
                any(HttpEntity.class),
                eq(PushbulletPushResponseDto.class)
        );
    }

    @Test
    void givesReadableErrorWhenAccessTokenIsUnauthorized() {
        HttpClientErrorException unauthorized =
                HttpClientErrorException.create(
                        HttpStatus.UNAUTHORIZED,
                        "Unauthorized",
                        HttpHeaders.EMPTY,
                        new byte[0],
                        StandardCharsets.UTF_8
                );

        when(restTemplate.postForEntity(
                eq(API_URL),
                any(HttpEntity.class),
                eq(PushbulletPushResponseDto.class)
        )).thenThrow(unauthorized);

        assertThatThrownBy(() ->
                pushbulletService.sendTestPush("제목", "내용")
        )
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("유효하지 않습니다");
    }

    @Test
    void rejectsResponseWithoutPushId() {
        when(restTemplate.postForEntity(
                eq(API_URL),
                any(HttpEntity.class),
                eq(PushbulletPushResponseDto.class)
        )).thenReturn(ResponseEntity.ok(
                new PushbulletPushResponseDto(
                        null,
                        "note",
                        null,
                        null
                )
        ));

        assertThatThrownBy(() ->
                pushbulletService.sendTestPush("제목", "내용")
        )
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("푸시 ID");
    }
}
