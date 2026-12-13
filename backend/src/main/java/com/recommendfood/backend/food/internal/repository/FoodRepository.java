package com.recommendfood.backend.food.internal.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.recommendfood.common.domain.Food;

public interface FoodRepository extends JpaRepository<Food, Long> {

    String JAPANESE_SEARCH_CONDITION = """
            from foods food join food_translations translated on translated.food_id=food.id and translated.locale='ja'
            where (:keyword='' or exists (select 1 from food_search_terms term
                where term.food_id=food.id and term.locale='ja'
                  and term.normalized_term like concat('%',:keyword,'%') escape '!'))
              and (:cuisineTypeCount=0 or food.cuisine_type in (:cuisineTypeCodes))
              and (:categoryCount=0 or food.category in (:categoryCodes))
              and (:tagCount=0 or (select count(distinct tag.tag) from food_tags tag
                    where tag.food_id=food.id and tag.tag in (:tagCodes))=:tagCount)
            """;

    /**
     * 일본어 검수 이름·별칭에 일치하는 음식을 중복 없이 조회한다.
     *
     * <p>검색어는 호출자가 일본어 정규화와 {@code !}를 사용한 LIKE 리터럴 이스케이프를 적용해야 한다.
     * 각 필터 개수가 0이면 해당 조건을 생략하며 코드 목록에는 SQL 바인딩용 대체값을 전달한다.
     * 요리 유형·카테고리는 그룹 내 OR, 태그는 모두 일치하는 조건이다.</p>
     *
     * @param keyword 정규화·이스케이프된 검색어. 빈 문자열이면 이름 조건 생략
     * @param cuisineTypeCodes 요리 유형 코드 목록
     * @param cuisineTypeCount 실제 요리 유형 필터 개수
     * @param categoryCodes 카테고리 코드 목록
     * @param categoryCount 실제 카테고리 필터 개수
     * @param tagCodes 태그 코드 목록
     * @param tagCount 실제 태그 필터 개수
     * @param pageable 조회할 범위. 최대 20개 제한은 호출자가 지정
     * @return 읽기 정렬키·음식 ID 순으로 정렬된 음식 목록
     */
    @Query(value = "select food.* " + JAPANESE_SEARCH_CONDITION + " order by translated.sort_key, food.id", nativeQuery = true)
    List<Food> searchJapaneseFoods(@Param("keyword") String keyword,
            @Param("cuisineTypeCodes") Collection<String> cuisineTypeCodes, @Param("cuisineTypeCount") int cuisineTypeCount,
            @Param("categoryCodes") Collection<String> categoryCodes, @Param("categoryCount") int categoryCount,
            @Param("tagCodes") Collection<String> tagCodes, @Param("tagCount") int tagCount, Pageable pageable);

    /**
     * 일본어 검색 목록과 동일한 검색어·필터 조건의 전체 일치 수를 조회한다.
     *
     * <p>검색어 정규화·이스케이프와 필터 개수/대체값은 목록 조회와 같은 계약을 따른다.</p>
     *
     * @param keyword 정규화·이스케이프된 검색어. 빈 문자열이면 이름 조건 생략
     * @param cuisineTypeCodes 요리 유형 코드 목록
     * @param cuisineTypeCount 실제 요리 유형 필터 개수
     * @param categoryCodes 카테고리 코드 목록
     * @param categoryCount 실제 카테고리 필터 개수
     * @param tagCodes 태그 코드 목록
     * @param tagCount 실제 태그 필터 개수
     * @return 목록의 20개 제한을 적용하지 않은 전체 일치 수
     */
    @Query(value = "select count(*) " + JAPANESE_SEARCH_CONDITION, nativeQuery = true)
    long countJapaneseFoods(@Param("keyword") String keyword,
            @Param("cuisineTypeCodes") Collection<String> cuisineTypeCodes, @Param("cuisineTypeCount") int cuisineTypeCount,
            @Param("categoryCodes") Collection<String> categoryCodes, @Param("categoryCount") int categoryCount,
            @Param("tagCodes") Collection<String> tagCodes, @Param("tagCount") int tagCount);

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
     * 특정 요리 유형 코드 목록에 해당하는 랜덤한 음식을 페이지 단위로 조회한다.
     * <p>
     * 이 메서드는 데이터베이스에서 {@code ORDER BY RAND()}를 사용하여 무작위 순서로 정렬된 음식 목록을 반환한다.
     * {@code Pageable} 객체를 이용하여 페이징 처리가 가능하다.
     *
     * @param cuisineTypeCodes 음식의 요리 유형을 지정하는 {@code String} 타입의 코드 컬렉션.
     *                     예를 들어, "KR", "US", "JP" 등의 요리 유형 코드를 포함한다.
     * @param pageable     페이지 정보를 담고 있는 {@code Pageable} 객체. 페이지 크기와 페이지 번호를 포함한다.
     * @return 특정 요리 유형 코드 목록에 해당하고, 페이지 크기만큼 랜덤하게 선택된 음식의 {@code List<Food>} 객체.
     *         각 요소는 {@code Food} 엔티티 객체이다.
     */
    @Query(value = "select * from foods where cuisine_type in (:cuisineTypeCodes) order by rand()", nativeQuery = true)
    List<Food> findRandomFoodsByCuisineTypeIn(@Param("cuisineTypeCodes") Collection<String> cuisineTypeCodes, Pageable pageable);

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
     * 특정 요리 유형 코드와 카테고리 코드 목록에 해당하는 랜덤한 음식을 페이지 단위로 조회한다.
     * <p>
     * 이 메서드는 데이터베이스에서 {@code ORDER BY RAND()}를 사용하여 무작위 순서로 정렬된 음식 목록을 반환한다.
     * {@code Pageable} 객체를 이용하여 페이징 처리가 가능하다.
     *
     * @param cuisineTypeCodes 음식의 요리 유형을 지정하는 {@code String} 타입의 코드 컬렉션.
     *                     예를 들어, "KR", "US", "JP" 등의 요리 유형 코드를 포함한다.
     * @param categoryCodes 음식의 카테고리를 지정하는 {@code String} 타입의 코드 컬렉션.
     *                      예를 들어, "BBQ", "SEAFOOD" 등의 카테고리 코드를 포함한다.
     * @param pageable 페이지 정보를 담고 있는 {@code Pageable} 객체. 페이지 크기와 페이지 번호를 포함한다.
     * @return 특정 요리 유형과 카테고리 코드 목록에 해당하고, 페이지 크기만큼 랜덤하게 선택된 음식의 {@code List<Food>} 객체.
     *         각 요소는 {@code Food} 엔티티 객체이다.
     */
    @Query(
            value = """
                    select *
                    from foods
                    where cuisine_type in (:cuisineTypeCodes)
                      and category in (:categoryCodes)
                    order by rand()
                    """,
            nativeQuery = true
    )
    List<Food> findRandomFoodsByCuisineTypeInAndCategoryIn(
            @Param("cuisineTypeCodes") Collection<String> cuisineTypeCodes,
            @Param("categoryCodes") Collection<String> categoryCodes,
            Pageable pageable
    );

    /**
     * 개인화 추천 필터에 일치하는 전체 후보 개수를 조회한다.
     *
     * @param cuisineTypeCodes 요리 유형 코드 목록
     * @param cuisineTypeCount 실제 요리 유형 필터 개수
     * @param categoryCodes 카테고리 코드 목록
     * @param categoryCount 실제 카테고리 필터 개수
     * @return 필터에 일치하는 음식 개수
     */
    @Query(
            value = """
                    select count(*)
                    from foods food
                    where (:cuisineTypeCount = 0
                           or food.cuisine_type in (:cuisineTypeCodes))
                      and (:categoryCount = 0
                           or food.category in (:categoryCodes))
                    """,
            nativeQuery = true
    )
    long countPersonalizedCandidates(
            @Param("cuisineTypeCodes") Collection<String> cuisineTypeCodes,
            @Param("cuisineTypeCount") int cuisineTypeCount,
            @Param("categoryCodes") Collection<String> categoryCodes,
            @Param("categoryCount") int categoryCount
    );

    /**
     * 전체 랜덤 정렬 없이 ID순 후보 구간을 조회한다.
     *
     * @param cuisineTypeCodes 요리 유형 코드 목록
     * @param cuisineTypeCount 실제 요리 유형 필터 개수
     * @param categoryCodes 카테고리 코드 목록
     * @param categoryCount 실제 카테고리 필터 개수
     * @param limit 조회할 후보 ID 개수
     * @param offset ID 정렬 결과에서 건너뛸 행 수
     * @return ID 오름차순 후보 음식 식별자
     */
    @Query(
            value = """
                    select food.id
                    from foods food
                    where (:cuisineTypeCount = 0
                           or food.cuisine_type in (:cuisineTypeCodes))
                      and (:categoryCount = 0
                           or food.category in (:categoryCodes))
                    order by food.id
                    limit :limit offset :offset
                    """,
            nativeQuery = true
    )
    List<Long> findPersonalizedCandidateIds(
            @Param("cuisineTypeCodes") Collection<String> cuisineTypeCodes,
            @Param("cuisineTypeCount") int cuisineTypeCount,
            @Param("categoryCodes") Collection<String> categoryCodes,
            @Param("categoryCount") int categoryCount,
            @Param("limit") int limit,
            @Param("offset") long offset
    );

    /**
     * 후보 음식과 점수 계산에 필요한 태그를 한 번에 조회한다.
     *
     * @param ids 후보 음식 식별자
     * @return 태그가 초기화된 후보 음식 목록
     */
    @Query("""
            select distinct food
            from Food food
            left join fetch food.tags
            where food.id in :ids
            """)
    List<Food> findAllPersonalizedCandidatesByIdIn(
            @Param("ids") Collection<Long> ids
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
     * <p>이 메서드는 제공된 검색 조건(키워드, 요리 유형 코드, 카테고리 코드, 태그 코드)과 일치하는 음식 목록을 반환한다.
     * 음식 이름을 기준으로 정렬하며, 특정 페이징 조건을 적용할 수 있다.
     *
     * @param keyword 음식 이름을 검색하기 위한 키워드. 빈 문자열("")인 경우 조건에서 제외된다.
     * @param cuisineTypeCodes 특정 요리 유형의 음식을 검색하기 위한 코드 목록.
     * @param cuisineTypeCount 실제 검색에 사용할 요리 유형 코드 개수.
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
                      and (:cuisineTypeCount = 0 or food.cuisine_type in (:cuisineTypeCodes))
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
            @Param("cuisineTypeCodes") Collection<String> cuisineTypeCodes,
            @Param("cuisineTypeCount") int cuisineTypeCount,
            @Param("categoryCodes") Collection<String> categoryCodes,
            @Param("categoryCount") int categoryCount,
            @Param("tagCodes") Collection<String> tagCodes,
            @Param("tagCount") int tagCount,
            Pageable pageable
    );

    /**
     * {@link #searchFoods}와 같은 조건으로 페이지 제한 없이 전체 음식 수를 조회한다.
     * 빈 코드 조건은 해당 개수를 0으로 전달한다.
     */
    @Query(value = """
            select count(*)
            from foods food
            where (:keyword = '' or food.name like concat('%', :keyword, '%'))
              and (:cuisineTypeCount = 0 or food.cuisine_type in (:cuisineTypeCodes))
              and (:categoryCount = 0 or food.category in (:categoryCodes))
              and (:tagCount = 0 or (
                  select count(distinct tag.tag)
                  from food_tags tag
                  where tag.food_id = food.id and tag.tag in (:tagCodes)
              ) = :tagCount)
            """, nativeQuery = true)
    long countSearchFoods(
            @Param("keyword") String keyword,
            @Param("cuisineTypeCodes") Collection<String> cuisineTypeCodes,
            @Param("cuisineTypeCount") int cuisineTypeCount,
            @Param("categoryCodes") Collection<String> categoryCodes,
            @Param("categoryCount") int categoryCount,
            @Param("tagCodes") Collection<String> tagCodes,
            @Param("tagCount") int tagCount
    );

}
