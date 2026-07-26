package com.recommendfood.backend.food;

import java.util.Collection;
import java.util.List;
import java.util.Map;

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

    /**
     * 정규화된 음식명과 정확히 일치하는 음식 ID를 한 번에 조회한다.
     *
     * @param normalizedNames 공백과 대소문자를 정규화한 음식명
     * @return 정규화된 음식명을 키로 하고 음식 ID를 값으로 하는 매핑
     */
    Map<String, Long> findFoodIdsByExactNames(Collection<String> normalizedNames);
}
