package com.recommendfood.backend.searchhistory;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 개인화 추천 노출을 품질 분석 이벤트로 저장하는 공개 인터페이스다.
 */
public interface FoodRecommendationEventRecorder {

    /**
     * 회원에게 반환한 추천 음식 순서를 저장한다.
     *
     * @param memberId 추천을 받은 회원 식별자
     * @param foodIds 응답 순서의 음식 식별자
     * @return 저장된 경우 클라이언트가 선택 이벤트에 사용할 추천 노출 식별자
     */
    Optional<UUID> recordExposure(UUID memberId, List<Long> foodIds);
}
