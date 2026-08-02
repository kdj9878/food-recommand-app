package com.recommendfood.batch.repository;

import com.recommendfood.batch.entity.MukbangSearchResult;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * YouTube 먹방 검색 결과를 조회하고 검색 조건별 보존 한도를 적용한다.
 */
public interface MukbangSearchResultRepository extends JpaRepository<MukbangSearchResult, Long> {

    /**
     * 요리 유형, 음식 이름, 검색어를 기준으로 정렬된 먹방 검색 결과를 조회하는 메서드.
     *
     * <p>해당 메서드는 주어진 요리 유형, 음식을 나타내는 이름, 검색어를 기반으로
     * 데이터베이스에서 검색 결과를 조회하며, {@code resultOrder} 값에 따라
     * 오름차순으로 정렬된 리스트를 반환한다.</p>
     *
     * @param cuisineType 검색하려는 요리 유형 코드. 예: "KR", "JP".
     * @param foodName 검색하려는 음식 이름. 예: "Kimchi", "Sushi".
     * @param query 검색에 사용된 검색어. 예: "mukbang", "eating show".
     * @return {@code MukbangSearchResult} 객체의 리스트로, 정렬된 검색 결과를 포함함.
     */
    List<MukbangSearchResult> findByCuisineTypeAndFoodNameAndQueryOrderByResultOrderAsc(
            String cuisineType,
            String foodName,
            String query
    );

    /**
     * 지정된 요리 유형, 음식 이름, 검색어, 비디오 ID에 해당하는 먹방 검색 결과를 조회하는 메서드.
     *
     * <p>이 메서드는 데이터베이스에서 주어진 조건에 일치하는 {@code MukbangSearchResult} 엔티티를
     * 하나만 반환하며, 결과가 없을 경우 빈 {@code Optional}을 반환한다.</p>
     *
     * @param cuisineType 검색하려는 요리 유형 코드. 예: "KR", "JP".
     * @param foodName 검색하려는 음식 이름. 예: "Kimchi", "Sushi".
     * @param query 검색에 사용된 검색어 문자열. 예: "mukbang", "eating show".
     * @param videoId 조회하려는 비디오의 고유 식별자. 예: "abc123".
     * @return 조건에 일치하는 {@code MukbangSearchResult}를 감싸는 {@code Optional} 객체.
     *         조건과 맞는 결과가 없으면 빈 {@code Optional}을 반환.
     */
    Optional<MukbangSearchResult> findByCuisineTypeAndFoodNameAndQueryAndVideoId(
            String cuisineType,
            String foodName,
            String query,
            String videoId
    );

    /**
     * 요리 유형, 음식 이름, 검색어 조합별 상위 결과만 남기고 나머지 검색 결과를 삭제한다.
     *
     * @param maxResultsPerQuery 각 조합별로 보존할 최대 검색 결과 개수
     * @param deleteBatchSize 한 번에 삭제할 최대 검색 결과 개수
     * @return 삭제된 검색 결과 개수
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
            value = """
                    delete target_results
                    from mukbang_search_results target_results
                    join (
                        select id
                        from (
                            select id,
                                   row_number() over (
                                       partition by cuisine_type, food_name, query
                                       order by result_order asc, id asc
                                   ) as row_num
                            from mukbang_search_results
                        ) ranked_results
                        where ranked_results.row_num > :maxResultsPerQuery
                        limit :deleteBatchSize
                    ) deletable_results on deletable_results.id = target_results.id
                    """,
            nativeQuery = true
    )
    int deleteResultsOverLimitPerQuery(
            @Param("maxResultsPerQuery") int maxResultsPerQuery,
            @Param("deleteBatchSize") int deleteBatchSize
    );
}
