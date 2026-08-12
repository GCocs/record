package com.skala.record.service;

import com.skala.record.repository.DietRecordRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;

@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationScheduler {

    static final String REMINDER_CRON = "0 0 20 * * *";
    static final String SEOUL_ZONE_ID = "Asia/Seoul";

    private final DietRecordRepository repository;
    private final PushbulletService pushbulletService;
    private final Clock seoulClock;

    // 매일 서울 시간 20:00:00에 오늘 기록 여부를 최종 확인합니다.
    @Scheduled(cron = REMINDER_CRON, zone = SEOUL_ZONE_ID)
    public void sendReminderToUnrecordedUsers() {
        LocalDate today = LocalDate.now(seoulClock);
        boolean hasRecord = repository.findByRecordDate(today).isPresent();

        if (!hasRecord) {
            log.info(
                    "오늘({}) 다이어트 기록이 없어 Pushbullet 푸시를 발송합니다.",
                    today
            );
            try {
                pushbulletService.sendReminderPush();
            } catch (Exception e) {
                log.error(
                        "Pushbullet 식단 기록 알림 발송에 실패했습니다.",
                        e
                );
            }
        } else {
            log.info(
                    "오늘({})은 이미 기록을 완료해 알림을 생략합니다.",
                    today
            );
        }
    }
}
