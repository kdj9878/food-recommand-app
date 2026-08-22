package com.recommendfood.backend.searchhistory.internal.application;

import static com.recommendfood.common.utils.ValidationUtils.requirePositive;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 검색 점수 정책 버전 전환 전 집계 준비 상태를 검증하는 설정이다.
 *
 * @param enabled 애플리케이션 시작 시 전환 검증을 수행할지 여부
 * @param minimumMemberCount 새 정책 버전으로 집계되어야 하는 최소 회원 수
 * @param maximumAggregateAge 허용할 최신 집계 결과의 최대 경과 시간
 */
@ConfigurationProperties(
        prefix = "app.search-history.preference-policy.transition-validation"
)
public record FoodSearchPreferencePolicyTransitionProperties(
        boolean enabled,
        long minimumMemberCount,
        Duration maximumAggregateAge
) {

    /**
     * 전환 검증 기준이 유효한 범위인지 확인한다.
     */
    public FoodSearchPreferencePolicyTransitionProperties {
        if (minimumMemberCount <= 0) {
            throw new IllegalArgumentException(
                    "정책 전환 최소 집계 회원 수는 0보다 커야 합니다."
            );
        }
        requirePositive(maximumAggregateAge, "정책 전환 집계 최대 경과 시간");
    }
}
