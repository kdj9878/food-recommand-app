package com.recommendfood.batch.config;

import java.time.Period;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 추천 품질 집계 보존 설정
 *
 * @param enabled 스케줄 실행 여부
 * @param cron 배치 실행 cron
 * @param retentionPeriod 품질 집계 보존 기간
 * @param deleteChunkSize 한 트랜잭션에서 삭제할 최대 행 수
 * @param protectedPolicyVersions 롤백을 위해 보존할 정책 버전
 */
@ConfigurationProperties(prefix = "food-search.recommendation-quality-retention")
public record FoodRecommendationQualityRetentionProperties(
        boolean enabled,
        String cron,
        Period retentionPeriod,
        int deleteChunkSize,
        List<String> protectedPolicyVersions
) {

    public FoodRecommendationQualityRetentionProperties {
        if (cron == null || cron.isBlank()) {
            throw new IllegalArgumentException(
                    "추천 품질 집계 보존 cron이 필요합니다."
            );
        }
        if (retentionPeriod == null || retentionPeriod.isZero()
                || retentionPeriod.isNegative()) {
            throw new IllegalArgumentException(
                    "추천 품질 집계 보존 기간은 0보다 커야 합니다."
            );
        }
        if (deleteChunkSize < 1) {
            throw new IllegalArgumentException(
                    "추천 품질 집계 삭제 chunk 크기는 1 이상이어야 합니다."
            );
        }
        cron = cron.strip();
        protectedPolicyVersions = protectedPolicyVersions == null
                ? List.of()
                : protectedPolicyVersions.stream()
                        .filter(version -> version != null && !version.isBlank())
                        .map(String::strip)
                        .distinct()
                        .toList();
    }
}
