package com.recommendfood.backend.searchhistory.internal.application;

import static com.recommendfood.common.utils.TextUtils.requireText;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 개인화 추천에서 조회할 검색 선호도 점수 정책을 정의한다.
 *
 * @param version 배치가 생성한 집계 결과의 점수 정책 버전
 */
@ConfigurationProperties(prefix = "app.search-history.preference-policy")
public record FoodSearchPreferencePolicyProperties(String version) {

    /**
     * 점수 정책 버전이 비어 있지 않은지 검증한다.
     */
    public FoodSearchPreferencePolicyProperties {
        version = requireText(version, "검색 선호도 점수 정책 버전");
    }
}
