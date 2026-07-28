package com.recommendfood.backend.searchhistory.internal.repository;

import java.time.Instant;

/**
 * 회원이 후보 음식을 마지막으로 선택한 시각의 읽기 전용 조회 결과이다.
 */
public interface FoodRecentSelectionProjection {

    /**
     * 선택된 음식 식별자를 반환한다.
     *
     * @return 음식 식별자
     */
    Long getFoodId();

    /**
     * 해당 음식을 가장 최근에 선택한 서버 시각을 반환한다.
     *
     * @return 마지막 선택 시각
     */
    Instant getLastSelectedAt();
}
