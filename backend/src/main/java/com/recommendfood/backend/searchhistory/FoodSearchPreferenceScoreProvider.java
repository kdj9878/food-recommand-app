package com.recommendfood.backend.searchhistory;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 음식 후보 목록에 회원의 검색 선호도 기반 최종 점수를 제공하는 공개 인터페이스이다.
 */
public interface FoodSearchPreferenceScoreProvider {

    /**
     * 회원의 선호도를 한 번 조회해 모든 후보의 최종 점수를 계산한다.
     *
     * @param memberId 추천을 요청한 회원 식별자
     * @param candidates 점수를 계산할 음식 후보 목록
     * @return 음식 ID를 키로 사용하는 최종 점수 맵
     */
    Map<Long, BigDecimal> calculateScores(
            UUID memberId,
            List<FoodSearchPreferenceCandidate> candidates
    );
}
