package com.recommendfood.batch.config;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 설정된 cron에 따라 Apple refresh token 철회 Job을 실행한다. */
@Component
class AppleTokenRevocationScheduler {
    private final AppleTokenRevocationProperties properties;
    private final AppleTokenRevocationJobLauncher launcher;

    AppleTokenRevocationScheduler(
            AppleTokenRevocationProperties properties,
            AppleTokenRevocationJobLauncher launcher
    ) {
        this.properties = properties;
        this.launcher = launcher;
    }

    /** 활성화된 경우 한국시간 기준 예약 실행을 시작한다. */
    @Scheduled(cron = "${member.apple-token-revocation.cron}", zone = "Asia/Seoul")
    void runScheduledRevocation() throws Exception {
        if (properties.enabled()) {
            launcher.run("scheduled");
        }
    }
}
