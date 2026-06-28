package com.recommendfood.batch.repository;

import com.recommendfood.batch.entity.MukbangSearchResult;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MukbangSearchResultRepository extends JpaRepository<MukbangSearchResult, Long> {

    List<MukbangSearchResult> findByCategoryAndFoodNameAndQueryOrderByResultOrderAsc(
            String category,
            String foodName,
            String query
    );

    Optional<MukbangSearchResult> findByCategoryAndFoodNameAndQueryAndVideoId(
            String category,
            String foodName,
            String query,
            String videoId
    );
}
