package com.recommendfood.batch.repository;

import com.recommendfood.common.domain.Food;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FoodRepository extends JpaRepository<Food, Long> {

    Optional<Food> findByCategoryAndName(String category, String name);
}
