package com.recommendfood.batch.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 탈퇴 회원 tombstone 보존 설정
 *
 * @param enabled 스케줄 실행 여부
 * @param cron 배치 실행 cron
 * @param retentionPeriod tombstone 보존 기간
 * @param deleteChunkSize 한 트랜잭션에서 삭제할 최대 회원 수
 */
@ConfigurationProperties(prefix = "member.tombstone-retention")
public record MemberTombstoneRetentionProperties(
        boolean enabled,
        String cron,
        Duration retentionPeriod,
        int deleteChunkSize
) {

    /**
     * 탈퇴 회원 tombstone 보존 설정을 검증하고 cron을 정규화한다.
     *
     * @throws IllegalArgumentException cron이 비어 있거나 보존 기간 또는 chunk 크기가 유효하지 않은 경우
     */
    public MemberTombstoneRetentionProperties {
        if (cron == null || cron.isBlank()) {
            // 예약 실행 시각이 없는 불완전한 설정 차단
            throw new IllegalArgumentException("탈퇴 회원 tombstone 보존 cron이 필요합니다.");
        }
        if (retentionPeriod == null || retentionPeriod.isZero()
                || retentionPeriod.isNegative()) {
            // 탈퇴 즉시 또는 미래 시점 삭제를 유발하는 기간 차단
            throw new IllegalArgumentException("탈퇴 회원 tombstone 보존 기간은 0보다 커야 합니다.");
        }
        if (deleteChunkSize < 1) {
            // 삭제 반복이 진행되지 않는 chunk 설정 차단
            throw new IllegalArgumentException("탈퇴 회원 tombstone 삭제 chunk 크기는 1 이상이어야 합니다.");
        }
        cron = cron.strip();
    }
}
