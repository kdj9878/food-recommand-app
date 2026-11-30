package com.recommendfood.batch.config;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 설정된 cron에 따라 Refresh Token 감사 레코드 보존 Job을 실행한다.
 */
@Component
class MemberRefreshTokenRetentionScheduler {

    private final MemberRefreshTokenRetentionProperties properties;
    private final MemberRefreshTokenRetentionJobLauncher launcher;

    MemberRefreshTokenRetentionScheduler(
            MemberRefreshTokenRetentionProperties properties,
            MemberRefreshTokenRetentionJobLauncher launcher
    ) {
        this.properties = properties;
        this.launcher = launcher;
    }

    @Scheduled(cron = "${member.refresh-token-retention.cron}", zone = "Asia/Seoul")
    void runScheduledRetention() throws Exception {
        if (properties.enabled()) {
            // 운영 설정에서 활성화된 예약 실행만 허용
            launcher.run("scheduled");
        }
    }
}
