package com.skala.record.controller;

import com.skala.record.service.NotificationScheduler;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/batch")
@RequiredArgsConstructor
public class BatchApiController {

    private final NotificationScheduler notificationScheduler;

    // (관리자용) 수동 미기록자 알림 배치 실행
    @PostMapping("/remind-trigger")
    public ResponseEntity<Map<String, String>> triggerReminder() {
        // 스케줄러 안에 있는 로직을 강제로 즉시 호출합니다.
        notificationScheduler.sendReminderToUnrecordedUsers();
        
        return ResponseEntity.ok(Map.of(
            "status", "success", 
            "message", "알림 발송 로직이 수동으로 실행되었습니다. 서버 로그를 확인해 주세요."
        ));
    }
}