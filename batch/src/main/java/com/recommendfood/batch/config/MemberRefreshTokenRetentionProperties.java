package com.recommendfood.batch.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 폐기·만료 Refresh Token 감사 레코드 보존 설정
 *
 * @param enabled 스케줄 실행 여부
 * @param cron 배치 실행 cron
 * @param retentionPeriod 토큰 사용 불가 시점 이후 보존 기간
 * @param deleteChunkSize 한 트랜잭션에서 삭제할 최대 토큰 수
 */
@ConfigurationProperties(prefix = "member.refresh-token-retention")
public record MemberRefreshTokenRetentionProperties(
        boolean enabled,
        String cron,
        Duration retentionPeriod,
        int deleteChunkSize
) {

    /**
     * Refresh Token 감사 레코드 보존 설정을 검증하고 cron을 정규화한다.
     *
     * @throws IllegalArgumentException cron이 비어 있거나 보존 기간 또는 chunk 크기가 유효하지 않은 경우
     */
    public MemberRefreshTokenRetentionProperties {
        if (cron == null || cron.isBlank()) {
            // 예약 실행 시각이 없는 불완전한 설정 차단
            throw new IllegalArgumentException("Refresh Token 보존 cron이 필요합니다.");
        }
        if (retentionPeriod == null || retentionPeriod.isZero()
                || retentionPeriod.isNegative()) {
            // 토큰 재사용 탐지 기간을 없애는 설정 차단
            throw new IllegalArgumentException("Refresh Token 보존 기간은 0보다 커야 합니다.");
        }
        if (deleteChunkSize < 1) {
            // 삭제 반복이 진행되지 않는 chunk 설정 차단
            throw new IllegalArgumentException("Refresh Token 삭제 chunk 크기는 1 이상이어야 합니다.");
        }
        cron = cron.strip();
    }
}
