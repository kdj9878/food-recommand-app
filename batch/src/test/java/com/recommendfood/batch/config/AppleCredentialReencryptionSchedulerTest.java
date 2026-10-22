package com.recommendfood.batch.config;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.util.Base64;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AppleCredentialReencryptionSchedulerTest {

    @DisplayName("재암호화 배치가 활성화되면 예약 실행한다")
    @Test
    void runsWhenEnabled() throws Exception {
        AppleCredentialReencryptionJobLauncher launcher =
                mock(AppleCredentialReencryptionJobLauncher.class);
        var scheduler = new AppleCredentialReencryptionScheduler(properties(true), launcher);

        scheduler.runScheduledReencryption();

        verify(launcher).run("scheduled");
    }

    @DisplayName("재암호화 배치가 비활성화되면 예약 실행하지 않는다")
    @Test
    void skipsWhenDisabled() throws Exception {
        AppleCredentialReencryptionJobLauncher launcher =
                mock(AppleCredentialReencryptionJobLauncher.class);
        var scheduler = new AppleCredentialReencryptionScheduler(properties(false), launcher);

        scheduler.runScheduledReencryption();

        verify(launcher, never()).run("scheduled");
    }

    private AppleCredentialReencryptionProperties properties(boolean enabled) {
        String key = Base64.getEncoder().encodeToString(new byte[32]);
        return new AppleCredentialReencryptionProperties(
                enabled, "0 */5 * * * *", 100, "v2", "v2=" + key
        );
    }
}
