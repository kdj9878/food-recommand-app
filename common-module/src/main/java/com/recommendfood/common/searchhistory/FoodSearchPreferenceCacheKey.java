package com.recommendfood.common.searchhistory;

import static java.util.Objects.requireNonNull;

import java.util.UUID;

/**
 * API와 배치가 공유하는 검색 선호도 Redis 캐시 키 규칙이다.
 */
public final class FoodSearchPreferenceCacheKey {

    private static final String PREFIX = "food-search:preference:";

    private FoodSearchPreferenceCacheKey() {
    }

    /**
     * 회원과 점수 정책 버전별 검색 선호도 캐시 키를 생성한다.
     *
     * @param memberId 회원 식별자
     * @param policyVersion 점수 정책 버전
     * @return Redis 검색 선호도 캐시 키
     * @throws NullPointerException 회원 식별자가 {@code null}인 경우
     * @throws IllegalArgumentException 정책 버전이 비어 있는 경우
     */
    public static String of(UUID memberId, String policyVersion) {
        requireNonNull(memberId, "회원 ID가 필요합니다.");
        if (policyVersion == null || policyVersion.isBlank()) {
            throw new IllegalArgumentException("검색 점수 정책 버전이 필요합니다.");
        }
        return PREFIX + memberId + ":" + policyVersion;
    }

    /**
     * 회원의 모든 정책 버전 캐시를 찾는 Redis scan 패턴을 생성한다.
     *
     * @param memberId 회원 식별자
     * @return 회원별 검색 선호도 캐시 scan 패턴
     */
    public static String memberPattern(UUID memberId) {
        return PREFIX + requireNonNull(memberId, "회원 ID가 필요합니다.") + ":*";
    }
}
