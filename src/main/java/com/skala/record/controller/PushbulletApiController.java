package com.skala.record.controller;

import com.skala.record.dto.PushbulletConnectionStatusDto;
import com.skala.record.dto.PushbulletTestRequestDto;
import com.skala.record.service.PushbulletService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/v1/pushbullet")
@RequiredArgsConstructor
public class PushbulletApiController {

    private static final String DEFAULT_TEST_TITLE =
            "식단 기록 알림 테스트";
    private static final String DEFAULT_TEST_BODY =
            "Pushbullet 푸시 알림이 정상적으로 연결되었습니다.";

    private final PushbulletService pushbulletService;

    @GetMapping("/status")
    public ResponseEntity<PushbulletConnectionStatusDto> getStatus() {
        return ResponseEntity.ok(
                pushbulletService.getConnectionStatus()
        );
    }

    @PostMapping("/pushes/test")
    public ResponseEntity<Map<String, String>> sendTestPush(
            @RequestBody(required = false)
            PushbulletTestRequestDto request
    ) {
        String title = request == null
                || !StringUtils.hasText(request.title())
                ? DEFAULT_TEST_TITLE
                : request.title();
        String body = request == null
                || !StringUtils.hasText(request.body())
                ? DEFAULT_TEST_BODY
                : request.body();

        try {
            String pushId = pushbulletService.sendTestPush(
                    title,
                    body
            );

            return ResponseEntity.ok(Map.of(
                    "status", "success",
                    "message", "테스트 푸시를 발송했습니다.",
                    "pushId", pushId
            ));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of(
                    "status", "error",
                    "message", e.getMessage()
            ));
        } catch (Exception e) {
            log.error("Pushbullet 테스트 푸시 발송 실패", e);

            return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .body(Map.of(
                            "status", "error",
                            "message", readableMessage(e)
                    ));
        }
    }

    private String readableMessage(Exception exception) {
        return StringUtils.hasText(exception.getMessage())
                ? exception.getMessage()
                : "Pushbullet 푸시 발송에 실패했습니다. 서버 로그를 확인해 주세요.";
    }
}
