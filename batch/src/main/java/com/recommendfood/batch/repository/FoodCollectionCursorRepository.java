package com.recommendfood.batch.repository;

import com.recommendfood.batch.entity.FoodCollectionCursor;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * 요리 유형별 먹방 수집 진행 위치를 저장한다.
 */
public interface FoodCollectionCursorRepository extends JpaRepository<FoodCollectionCursor, Long> {

    /**
     * 주어진 요리 유형에 해당하는 음식 컬렉션 커서를 조회하는 메서드.
     *
     * <p>이 메서드는 데이터베이스에서 특정 {@code cuisineType} 값을 가지는
     * {@code FoodCollectionCursor} 엔티티를 검색하며, 결과가 없을 경우
     * 빈 {@code Optional} 객체를 반환한다.</p>
     *
     * @param cuisineType 검색하려는 음식 요리 유형 코드. 예: "KR", "CN".
     * @return 조건에 해당하는 {@code FoodCollectionCursor}를 감싸는 {@code Optional} 객체.
     *         조건에 맞는 결과가 없으면 빈 {@code Optional}을 반환.
     */
    Optional<FoodCollectionCursor> findByCuisineType(String cuisineType);
}
