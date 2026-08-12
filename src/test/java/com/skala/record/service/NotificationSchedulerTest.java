package com.skala.record.service;

import com.skala.record.entity.DietRecord;
import com.skala.record.repository.DietRecordRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.support.CronExpression;

import java.lang.reflect.Method;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationSchedulerTest {

    private static final ZoneId SEOUL_ZONE =
            ZoneId.of("Asia/Seoul");
    private static final LocalDate TEST_DATE =
            LocalDate.of(2026, 8, 11);

    @Mock
    private DietRecordRepository repository;

    @Mock
    private PushbulletService pushbulletService;

    private NotificationScheduler scheduler;

    @BeforeEach
    void setUp() {
        Clock eightPmInSeoul = Clock.fixed(
                Instant.parse("2026-08-11T11:00:00Z"),
                SEOUL_ZONE
        );
        scheduler = new NotificationScheduler(
                repository,
                pushbulletService,
                eightPmInSeoul
        );
    }

    @Test
    void runsEveryDayAtEightPmInSeoul() throws Exception {
        Method method = NotificationScheduler.class
                .getDeclaredMethod(
                        "sendReminderToUnrecordedUsers"
                );
        Scheduled scheduled = method.getAnnotation(
                Scheduled.class
        );

        assertThat(scheduled).isNotNull();
        assertThat(scheduled.cron())
                .isEqualTo("0 0 20 * * *");
        assertThat(scheduled.zone())
                .isEqualTo("Asia/Seoul");

        CronExpression cron = CronExpression.parse(
                scheduled.cron()
        );
        LocalDateTime nextExecution = cron.next(
                LocalDateTime.of(2026, 8, 11, 19, 59, 59)
        );
        assertThat(nextExecution).isEqualTo(
                LocalDateTime.of(2026, 8, 11, 20, 0)
        );
    }

    @Test
    void sendsPushAtEightPmWhenTodayHasNoRecord() {
        when(repository.findByRecordDate(TEST_DATE))
                .thenReturn(Optional.empty());

        scheduler.sendReminderToUnrecordedUsers();

        verify(repository).findByRecordDate(TEST_DATE);
        verify(pushbulletService).sendReminderPush();
    }

    @Test
    void skipsPushAtEightPmWhenTodayAlreadyHasRecord() {
        when(repository.findByRecordDate(TEST_DATE))
                .thenReturn(Optional.of(new DietRecord()));

        scheduler.sendReminderToUnrecordedUsers();

        verify(repository).findByRecordDate(TEST_DATE);
        verify(pushbulletService, never()).sendReminderPush();
    }

    @Test
    void keepsSchedulerAliveWhenPushApiFails() {
        when(repository.findByRecordDate(TEST_DATE))
                .thenReturn(Optional.empty());
        when(pushbulletService.sendReminderPush())
                .thenThrow(new IllegalStateException("API error"));

        scheduler.sendReminderToUnrecordedUsers();

        verify(pushbulletService).sendReminderPush();
    }
}
