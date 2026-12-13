package com.recommendfood.batch.repository;

import com.recommendfood.common.domain.Food;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * 먹방 수집과 검색 선호도 집계에 필요한 음식 데이터를 조회하고 저장한다.
 */
public interface FoodRepository extends JpaRepository<Food, Long> {

    /**
     * 일본어 검수본의 정규화 이름·별칭과 정확히 일치하는 음식 후보를 조회한다.
     *
     * <p>한 검색어가 여러 음식을 가리키면 모든 후보를 반환한다.
     * 유일한 음식인지 판정하고 점수에 반영하는 책임은 호출자에게 있다.</p>
     *
     * @param names 일본어 공통 규칙으로 정규화한 비어 있지 않은 검색어 집합
     * @return 검색어·음식 ID별 고유 후보. 부분 일치는 제외
     */
    @Query(value = "select distinct normalized_term as normalizedTerm, food_id as foodId "
            + "from food_search_terms where locale='ja' and normalized_term in (:names)", nativeQuery = true)
    List<JapaneseNameMatch> findJapaneseNamesIn(@Param("names") Collection<String> names);

    interface JapaneseNameMatch {
        String getNormalizedTerm();
        Long getFoodId();
    }

    /**
     * 영상 수집 대상으로 사용할 등록 음식을 안정적인 순서로 조회한다.
     *
     * @return 요리 유형과 ID 오름차순 음식 목록
     */
    List<Food> findAllByOrderByCuisineTypeAscIdAsc();

    /**
     * 정규화된 음식명과 정확히 일치하는 음식을 한 번에 조회한다.
     *
     * @param normalizedNames 소문자로 정규화된 음식명
     * @return 정확히 일치하는 음식
     */
    @Query("select food from Food food where lower(food.name) in :normalizedNames")
    List<Food> findAllByNormalizedNameIn(
            @Param("normalizedNames") Collection<String> normalizedNames
    );

    /**
     * 주어진 요리 유형, 카테고리, 이름에 해당하는 음식을 조회하는 메서드.
     *
     * <p>이 메서드는 데이터베이스에서 특정 요리 유형, 카테고리, 이름에 일치하는
     * {@code Food} 엔티티를 검색하며, 결과가 없을 경우 빈 {@code Optional}을 반환한다.</p>
     *
     * @param cuisineType 검색하려는 음식 요리 유형 코드
     * @param category 검색하려는 음식 카테고리 코드
     * @param name 검색하려는 음식 이름
     * @return 조건에 일치하는 {@code Food}를 감싸는 {@code Optional} 객체.
     *         조건과 맞는 결과가 없으면 빈 {@code Optional}을 반환.
     */
    Optional<Food> findByCuisineTypeAndCategoryAndName(String cuisineType, String category, String name);
}
