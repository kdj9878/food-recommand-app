package com.recommendfood.batch.repository;

import com.recommendfood.batch.entity.FoodCollectionCursor;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FoodCollectionCursorRepository extends JpaRepository<FoodCollectionCursor, Long> {

    Optional<FoodCollectionCursor> findByCategory(String category);
}
