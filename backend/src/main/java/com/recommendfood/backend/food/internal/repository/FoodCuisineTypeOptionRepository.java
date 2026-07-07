package com.recommendfood.backend.food.internal.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.recommendfood.backend.food.internal.domain.FoodCuisineTypeOption;

public interface FoodCuisineTypeOptionRepository extends JpaRepository<FoodCuisineTypeOption, String> {

    /**
     * 옵션 코드({@code optionCd})를 기준으로
     * 오름차순 정렬된 모든 음식 요리 유형 옵션 목록을 조회한다.
     *
     * @return 정렬된 {@code FoodCuisineTypeOption} 엔티티 객체의 리스트.
     *         조회 결과가 없을 경우 빈 리스트를 반환한다.
     */
    List<FoodCuisineTypeOption> findAllByOrderByOptionCdAsc();
}
