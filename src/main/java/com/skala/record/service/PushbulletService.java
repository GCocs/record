package com.skala.record.service;

import com.skala.record.config.PushbulletProperties;
import com.skala.record.dto.PushbulletConnectionStatusDto;
import com.skala.record.dto.PushbulletPushRequestDto;
import com.skala.record.dto.PushbulletPushResponseDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

@Slf4j
@Service
@RequiredArgsConstructor
public class PushbulletService {

    private static final String ACCESS_TOKEN_HEADER = "Access-Token";

    private final PushbulletProperties pushbulletProperties;
    private final RestTemplate pushbulletRestTemplate;

    public String sendReminderPush() {
        return sendNote(
                pushbulletProperties.reminderTitle(),
                pushbulletProperties.reminderBody()
        );
    }

    public String sendTestPush(String title, String body) {
        return sendNote(title, body);
    }

    public PushbulletConnectionStatusDto getConnectionStatus() {
        boolean configured = StringUtils.hasText(
                pushbulletProperties.accessToken()
        ) && StringUtils.hasText(pushbulletProperties.apiUrl());

        String message = configured
                ? "Pushbullet API가 설정되어 푸시를 발송할 수 있습니다."
                : "Pushbullet 액세스 토큰과 API URL 설정이 필요합니다.";

        return new PushbulletConnectionStatusDto(
                configured,
                pushbulletProperties.apiUrl(),
                message
        );
    }

    private String sendNote(String title, String body) {
        validateConfiguration();
        validateNote(title, body);

        HttpHeaders headers = new HttpHeaders();
        headers.set(
                ACCESS_TOKEN_HEADER,
                pushbulletProperties.accessToken().trim()
        );
        headers.setContentType(MediaType.APPLICATION_JSON);

        PushbulletPushRequestDto push =
                PushbulletPushRequestDto.note(
                        title.trim(),
                        body.trim()
                );
        HttpEntity<PushbulletPushRequestDto> request =
                new HttpEntity<>(push, headers);

        try {
            ResponseEntity<PushbulletPushResponseDto> response =
                    pushbulletRestTemplate.postForEntity(
                            pushbulletProperties.apiUrl(),
                            request,
                            PushbulletPushResponseDto.class
                    );

            PushbulletPushResponseDto responseBody =
                    response.getBody();
            if (responseBody == null
                    || !StringUtils.hasText(responseBody.iden())) {
                throw new IllegalStateException(
                        "Pushbullet 응답에 푸시 ID가 없습니다."
                );
            }

            log.info(
                    "Pushbullet 푸시 발송 완료. pushId={}",
                    responseBody.iden()
            );
            return responseBody.iden();
        } catch (HttpClientErrorException.Unauthorized e) {
            throw new IllegalStateException(
                    "Pushbullet 액세스 토큰이 유효하지 않습니다.",
                    e
            );
        } catch (HttpClientErrorException.TooManyRequests e) {
            throw new IllegalStateException(
                    "Pushbullet 월간 푸시 한도를 초과했습니다.",
                    e
            );
        } catch (RestClientException e) {
            throw new IllegalStateException(
                    "Pushbullet API 호출에 실패했습니다.",
                    e
            );
        }
    }

    private void validateConfiguration() {
        if (!StringUtils.hasText(
                pushbulletProperties.accessToken()
        )) {
            throw new IllegalStateException(
                    "PUSHBULLET_ACCESS_TOKEN 설정이 필요합니다."
            );
        }

        if (!StringUtils.hasText(pushbulletProperties.apiUrl())) {
            throw new IllegalStateException(
                    "pushbullet.api-url 설정이 필요합니다."
            );
        }
    }

    private void validateNote(String title, String body) {
        if (!StringUtils.hasText(title)) {
            throw new IllegalArgumentException(
                    "푸시 제목은 비어 있을 수 없습니다."
            );
        }

        if (!StringUtils.hasText(body)) {
            throw new IllegalArgumentException(
                    "푸시 내용은 비어 있을 수 없습니다."
            );
        }
    }
}
