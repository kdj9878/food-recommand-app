package com.recommendfood.batch.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 먹방 검색 결과 캐시 정리 설정이다.
 *
 * @param enabled 스케줄 실행 여부
 * @param cron 배치 실행 cron
 * @param maxResultsPerQuery 검색 조건별 보존할 최대 결과 수
 * @param deleteBatchSize 한 번의 삭제 쿼리에서 처리할 최대 행 수
 */
@ConfigurationProperties(prefix = "mukbang.search-result-retention")
public record MukbangSearchResultRetentionProperties(
        boolean enabled,
        String cron,
        int maxResultsPerQuery,
        int deleteBatchSize
) {
}
