package com.recommendfood.backend.searchhistory.internal.application;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 검색 선호도 Redis 캐시 정책을 정의한다.
 *
 * @param ttl 검색 선호도 집계 결과의 캐시 유지 시간
 */
@ConfigurationProperties(prefix = "app.search-history.preference-cache")
public record FoodSearchPreferenceCacheProperties(Duration ttl) {

    /**
     * 캐시 설정값을 검증한다.
     *
     * @throws IllegalArgumentException TTL이 없거나 1ms보다 짧은 경우
     */
    public FoodSearchPreferenceCacheProperties {
        if (ttl == null || ttl.toMillis() < 1) {
            throw new IllegalArgumentException("검색 선호도 캐시 TTL은 1ms 이상이어야 합니다.");
        }
    }
}
