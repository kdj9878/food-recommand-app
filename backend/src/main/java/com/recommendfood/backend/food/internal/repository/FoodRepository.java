package com.recommendfood.backend.food.internal.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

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

    List<Food> findAllByIdIn(Collection<Long> ids);
}
