package com.recommendfood.batch.config;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AppleTokenRevocationSchedulerTest {

    @DisplayName("철회 배치가 활성화되면 예약 실행한다")
    @Test
    void runsWhenEnabled() throws Exception {
        AppleTokenRevocationJobLauncher launcher = mock(AppleTokenRevocationJobLauncher.class);
        var scheduler = new AppleTokenRevocationScheduler(
                AppleTokenRevocationPropertiesTest.properties(true, 10),
                launcher
        );

        scheduler.runScheduledRevocation();

        verify(launcher).run("scheduled");
    }

    @DisplayName("철회 배치가 비활성화되면 예약 실행하지 않는다")
    @Test
    void skipsWhenDisabled() throws Exception {
        AppleTokenRevocationJobLauncher launcher = mock(AppleTokenRevocationJobLauncher.class);
        var scheduler = new AppleTokenRevocationScheduler(
                AppleTokenRevocationPropertiesTest.properties(false, 10),
                launcher
        );

        scheduler.runScheduledRevocation();

        verify(launcher, never()).run("scheduled");
    }
}
