package com.recommendfood.backend.searchhistory.internal.application;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 음식 검색 이력 저장 정책에 사용하는 설정값이다.
 *
 * @param duplicateTtl 동일 검색으로 처리할 Redis 키의 유지 시간
 */
@ConfigurationProperties(prefix = "app.search-history")
public record FoodSearchHistoryProperties(Duration duplicateTtl) {

    /**
     * 검색 이력 설정값을 검증한다.
     *
     * @throws IllegalArgumentException 중복 TTL이 없거나 1ms보다 짧은 경우
     */
    public FoodSearchHistoryProperties {
        if (duplicateTtl == null || duplicateTtl.toMillis() < 1) {
            throw new IllegalArgumentException("검색 이력 중복 TTL은 1ms 이상이어야 합니다.");
        }
    }
}
