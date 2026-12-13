package com.recommendfood.backend.food;

import java.util.List;
import com.recommendfood.common.localization.ContentLanguage;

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
     * 요청 언어의 검수본으로 음식 정보를 조회한다.
     *
     * <p>음식 ID를 유지하며 존재하지 않는 ID는 결과에서 제외한다.
     * 일본어 핵심 검수본이 없으면 한국어로 대체하지 않고 조회에 실패한다.</p>
     *
     * @param ids 음식 ID 목록
     * @param language 표시 언어. null은 한국어
     * @return 존재하는 음식의 요청 언어 요약
     * @throws com.recommendfood.backend.common.localization.ContentLanguageUnavailableException
     *         일본어 핵심 검수본을 제공할 수 없는 경우
     */
    List<FoodSummary> findFoodsByIds(List<Long> ids, ContentLanguage language);
}
