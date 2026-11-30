package com.recommendfood.batch.config;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 설정된 cron에 따라 Apple credential 재암호화 Job을 실행한다. */
@Component
class AppleCredentialReencryptionScheduler {
    private final AppleCredentialReencryptionProperties properties;
    private final AppleCredentialReencryptionJobLauncher launcher;

    AppleCredentialReencryptionScheduler(
            AppleCredentialReencryptionProperties properties,
            AppleCredentialReencryptionJobLauncher launcher
    ) {
        this.properties = properties;
        this.launcher = launcher;
    }

    /** 활성화된 경우 한국시간 기준 예약 실행을 시작한다. */
    @Scheduled(cron = "${member.apple-credential-reencryption.cron}", zone = "Asia/Seoul")
    void runScheduledReencryption() throws Exception {
        if (properties.enabled()) {
            launcher.run("scheduled");
        }
    }
}
