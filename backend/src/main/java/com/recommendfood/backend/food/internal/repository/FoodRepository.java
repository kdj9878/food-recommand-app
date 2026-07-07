package com.recommendfood.backend.food.internal.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.recommendfood.common.domain.Food;

public interface FoodRepository extends JpaRepository<Food, Long> {

    /**
     * 랜덤한 음식을 페이지 단위로 조회한다.
     * <p>
     * 이 메서드는 데이터베이스에서 {@code ORDER BY RAND()}를 사용하여 무작위 순서로 정렬된 음식 목록을 반환한다.
     * {@code Pageable} 객체를 이용하여 페이징 처리가 가능하다.
     *
     * @param pageable 페이지 정보를 담고 있는 {@code Pageable} 객체. 페이지 크기와 페이지 번호를 포함한다.
     * @return 페이지 크기만큼 랜덤하게 선택된 음식 목록. 각 요소는 {@code Food} 엔티티 객체이다.
     */
    @Query(value = "select * from foods order by rand()", nativeQuery = true)
    List<Food> findRandomFoods(Pageable pageable);

    /**
     * 특정 국가 코드 목록에 해당하는 랜덤한 음식을 페이지 단위로 조회한다.
     * <p>
     * 이 메서드는 데이터베이스에서 {@code ORDER BY RAND()}를 사용하여 무작위 순서로 정렬된 음식 목록을 반환한다.
     * {@code Pageable} 객체를 이용하여 페이징 처리가 가능하다.
     *
     * @param countryCodes 음식의 국가를 지정하는 {@code String} 타입의 코드 컬렉션.
     *                     예를 들어, "KR", "US", "JP" 등의 국가 코드를 포함한다.
     * @param pageable     페이지 정보를 담고 있는 {@code Pageable} 객체. 페이지 크기와 페이지 번호를 포함한다.
     * @return 특정 국가 코드 목록에 해당하고, 페이지 크기만큼 랜덤하게 선택된 음식의 {@code List<Food>} 객체.
     *         각 요소는 {@code Food} 엔티티 객체이다.
     */
    @Query(value = "select * from foods where country in (:countryCodes) order by rand()", nativeQuery = true)
    List<Food> findRandomFoodsByCountryIn(@Param("countryCodes") Collection<String> countryCodes, Pageable pageable);

    /**
     * 특정 카테고리 코드 목록에 해당하는 랜덤한 음식을 페이지 단위로 조회한다.
     * <p>
     * 이 메서드는 데이터베이스에서 {@code ORDER BY RAND()}를 사용하여 무작위 순서로 정렬된 음식 목록을 반환한다.
     * {@code Pageable} 객체를 이용하여 페이징 처리가 가능하다.
     *
     * @param categoryCodes 음식의 카테고리를 지정하는 {@code String} 타입의 코드 컬렉션.
     *                      예를 들어, "BBQ", "SEAFOOD" 등의 카테고리 코드를 포함한다.
     * @param pageable      페이지 정보를 담고 있는 {@code Pageable} 객체. 페이지 크기와 페이지 번호를 포함한다.
     * @return 특정 카테고리 코드 목록에 해당하고, 페이지 크기만큼 랜덤하게 선택된 음식의 {@code List<Food>} 객체.
     *         각 요소는 {@code Food} 엔티티 객체이다.
     */
    @Query(value = "select * from foods where category in (:categoryCodes) order by rand()", nativeQuery = true)
    List<Food> findRandomFoodsByCategoryIn(@Param("categoryCodes") Collection<String> categoryCodes, Pageable pageable);

    /**
     * 특정 국가 코드와 카테고리 코드 목록에 해당하는 랜덤한 음식을 페이지 단위로 조회한다.
     * <p>
     * 이 메서드는 데이터베이스에서 {@code ORDER BY RAND()}를 사용하여 무작위 순서로 정렬된 음식 목록을 반환한다.
     * {@code Pageable} 객체를 이용하여 페이징 처리가 가능하다.
     *
     * @param countryCodes 음식의 국가를 지정하는 {@code String} 타입의 코드 컬렉션.
     *                     예를 들어, "KR", "US", "JP" 등의 국가 코드를 포함한다.
     * @param categoryCodes 음식의 카테고리를 지정하는 {@code String} 타입의 코드 컬렉션.
     *                      예를 들어, "BBQ", "SEAFOOD" 등의 카테고리 코드를 포함한다.
     * @param pageable 페이지 정보를 담고 있는 {@code Pageable} 객체. 페이지 크기와 페이지 번호를 포함한다.
     * @return 특정 국가와 카테고리 코드 목록에 해당하고, 페이지 크기만큼 랜덤하게 선택된 음식의 {@code List<Food>} 객체.
     *         각 요소는 {@code Food} 엔티티 객체이다.
     */
    @Query(
            value = """
                    select *
                    from foods
                    where country in (:countryCodes)
                      and category in (:categoryCodes)
                    order by rand()
                    """,
            nativeQuery = true
    )
    List<Food> findRandomFoodsByCountryInAndCategoryIn(
            @Param("countryCodes") Collection<String> countryCodes,
            @Param("categoryCodes") Collection<String> categoryCodes,
            Pageable pageable
    );

    /**
     * 주어진 ID 컬렉션에 해당하는 모든 음식을 조회한다.
     *
     * @param ids 조회할 음식의 ID를 담고 있는 {@code Collection<Long>} 객체.
     *            각 요소는 음식을 식별하는 고유 ID를 나타낸다.
     * @return ID 조건에 해당하는 {@code Food} 엔티티 객체의 리스트.
     *         조회 결과가 없을 경우 빈 리스트를 반환한다.
     */
    List<Food> findAllByIdIn(Collection<Long> ids);

    /**
     * 음식 목록을 검색하는 메서드.
     *
     * <p>이 메서드는 제공된 검색 조건(키워드, 국가 코드, 카테고리 코드, 태그 코드)과 일치하는 음식 목록을 반환한다.
     * 음식 이름을 기준으로 정렬하며, 특정 페이징 조건을 적용할 수 있다.
     *
     * @param keyword 음식 이름을 검색하기 위한 키워드. 빈 문자열("")인 경우 조건에서 제외된다.
     * @param countryCodes 특정 국가의 음식을 검색하기 위한 코드 목록.
     * @param countryCount 실제 검색에 사용할 국가 코드 개수.
     * @param categoryCodes 특정 카테고리의 음식을 검색하기 위한 코드 목록.
     * @param categoryCount 실제 검색에 사용할 카테고리 코드 개수.
     * @param tagCodes 검색 조건에 포함할 태그 코드의 컬렉션. {@code tagCount}와 함께 사용된다.
     * @param tagCount 태그 코드의 개수를 지정한다. {@code tagCodes} 안의 태그가 음식과 일치하는 개수와 같을 경우 검색된다.
     * @param pageable 결과를 페이징 처리하기 위한 {@code Pageable} 객체. 페이지 크기와 페이지 번호를 포함한다.
     * @return 검색 조건에 맞는 음식 목록. 각 요소는 {@code Food} 엔티티 객체이다.
     */
    @Query(
            value = """
                    select *
                    from foods food
                    where (:keyword = '' or food.name like concat('%', :keyword, '%'))
                      and (:countryCount = 0 or food.country in (:countryCodes))
                      and (:categoryCount = 0 or food.category in (:categoryCodes))
                      and (
                          :tagCount = 0
                          or (
                              select count(distinct tag.tag)
                              from food_tags tag
                              where tag.food_id = food.id
                                and tag.tag in (:tagCodes)
                          ) = :tagCount
                      )
                    order by food.name asc
                    """,
            nativeQuery = true
    )
    List<Food> searchFoods(
            @Param("keyword") String keyword,
            @Param("countryCodes") Collection<String> countryCodes,
            @Param("countryCount") int countryCount,
            @Param("categoryCodes") Collection<String> categoryCodes,
            @Param("categoryCount") int categoryCount,
            @Param("tagCodes") Collection<String> tagCodes,
            @Param("tagCount") int tagCount,
            Pageable pageable
    );

}
