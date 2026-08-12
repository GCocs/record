package com.skala.record;

import com.skala.record.config.PushbulletProperties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class RecordApplicationTests {

    @Autowired
    private PushbulletProperties pushbulletProperties;

    @Test
    void contextLoads() {
    }

    @Test
    void loadsKoreanReminderFromYamlAsUtf8() {
        assertThat(pushbulletProperties.reminderTitle())
                .isEqualTo("오늘의 식단 기록 알림");
        assertThat(pushbulletProperties.reminderBody())
                .isEqualTo(
                        "오늘 식단 기록을 아직 작성하지 않았어요. "
                                + "잊기 전에 기록해 주세요!"
                );
    }
}
