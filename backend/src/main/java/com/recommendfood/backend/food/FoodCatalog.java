package com.recommendfood.backend.food;

import java.util.List;

/**
 * 다른 애플리케이션 모듈이 음식 카탈로그를 조회할 때 사용하는 공개 인터페이스이다.
 */
public interface FoodCatalog {

    /**
     * 음식 ID 목록에 해당하는 음식 정보를 조회한다.
     *
     * @param ids 조회할 음식 ID 목록
     * @return 존재하는 음식의 요약 정보
     */
    List<FoodSummary> findFoodsByIds(List<Long> ids);
}
