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

    /**
     * 추천 품질 집계 보존 설정을 검증하고 문자열 기반 설정을 정규화한다.
     *
     * <p>cron과 양수인 보존 기간·chunk 크기를 요구한다. 보호 정책 버전은 빈 값을 제거하고,
     * 앞뒤 공백 제거와 중복 제거를 거친 불변 목록으로 보관한다.</p>
     *
     * @throws IllegalArgumentException cron이 비어 있거나 보존 기간 또는 chunk 크기가 유효하지 않은 경우
     */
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
