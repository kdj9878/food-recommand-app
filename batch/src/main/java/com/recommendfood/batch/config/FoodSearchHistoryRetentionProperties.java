package com.recommendfood.batch.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 검색 이력 원본 보존 배치 설정
 *
 * @param enabled 스케줄 실행 여부
 * @param cron 배치 실행 cron
 * @param retentionPeriod 원본 데이터 보존 기간
 * @param deleteChunkSize 한 트랜잭션에서 삭제할 최대 행 수
 */
@ConfigurationProperties(prefix = "food-search.history-retention")
public record FoodSearchHistoryRetentionProperties(
        boolean enabled,
        String cron,
        Duration retentionPeriod,
        int deleteChunkSize
) {

    public FoodSearchHistoryRetentionProperties {
        if (cron == null || cron.isBlank()) {
            throw new IllegalArgumentException("검색 이력 보존 cron이 필요합니다.");
        }
        if (retentionPeriod == null || retentionPeriod.isNegative()
                || retentionPeriod.isZero()) {
            throw new IllegalArgumentException(
                    "검색 이력 보존 기간은 0보다 커야 합니다."
            );
        }
        if (deleteChunkSize < 1) {
            throw new IllegalArgumentException(
                    "검색 이력 삭제 chunk 크기는 1 이상이어야 합니다."
            );
        }
        cron = cron.strip();
    }
}
