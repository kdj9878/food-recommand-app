package com.recommendfood.batch.repository;

import com.recommendfood.common.domain.Food;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FoodRepository extends JpaRepository<Food, Long> {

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
