package com.recommendfood.backend.food.internal.repository;

import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.recommendfood.common.domain.MukbangVideo;

public interface MukbangVideoRepository extends JpaRepository<MukbangVideo, Long> {

    List<MukbangVideo> findByFood_Id(Long foodId, Pageable pageable);
}
