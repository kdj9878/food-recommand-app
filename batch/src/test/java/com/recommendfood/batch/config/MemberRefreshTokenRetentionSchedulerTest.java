package com.recommendfood.batch.config;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Duration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MemberRefreshTokenRetentionSchedulerTest {

    @DisplayName("보존 배치가 활성화되면 예약 실행한다")
    @Test
    void runsWhenEnabled() throws Exception {
        MemberRefreshTokenRetentionJobLauncher launcher =
                mock(MemberRefreshTokenRetentionJobLauncher.class);
        MemberRefreshTokenRetentionScheduler scheduler = new MemberRefreshTokenRetentionScheduler(
                properties(true),
                launcher
        );

        scheduler.runScheduledRetention();

        verify(launcher).run("scheduled");
    }

    @DisplayName("보존 배치가 비활성화되면 예약 실행하지 않는다")
    @Test
    void skipsWhenDisabled() throws Exception {
        MemberRefreshTokenRetentionJobLauncher launcher =
                mock(MemberRefreshTokenRetentionJobLauncher.class);
        MemberRefreshTokenRetentionScheduler scheduler = new MemberRefreshTokenRetentionScheduler(
                properties(false),
                launcher
        );

        scheduler.runScheduledRetention();

        verify(launcher, never()).run("scheduled");
    }

    private MemberRefreshTokenRetentionProperties properties(boolean enabled) {
        return new MemberRefreshTokenRetentionProperties(
                enabled,
                "0 30 7 * * *",
                Duration.ofDays(90),
                1000
        );
    }
}
