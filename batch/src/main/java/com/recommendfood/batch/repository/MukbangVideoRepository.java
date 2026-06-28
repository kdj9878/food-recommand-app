package com.recommendfood.batch.repository;

import com.recommendfood.common.domain.Food;
import com.recommendfood.common.domain.MukbangVideo;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MukbangVideoRepository extends JpaRepository<MukbangVideo, Long> {

    Optional<MukbangVideo> findByFoodAndVideoId(Food food, String videoId);
}
