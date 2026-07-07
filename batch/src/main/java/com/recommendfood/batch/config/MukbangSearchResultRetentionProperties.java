package com.recommendfood.batch.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 먹방 검색 결과 캐시 정리 설정.
 */
@ConfigurationProperties(prefix = "mukbang.search-result-retention")
public record MukbangSearchResultRetentionProperties(
        boolean enabled,
        String cron,
        int maxResultsPerQuery,
        int deleteBatchSize
) {
}
