package com.recommendfood.backend.likes.internal.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.recommendfood.backend.likes.internal.domain.LikedFood;

public interface LikedFoodRepository extends JpaRepository<LikedFood, Long> {

    List<LikedFood> findByMemberIdOrderByCreatedAtDesc(Long memberId);

    void deleteByMemberIdAndFoodId(Long memberId, Long foodId);

    void deleteByMemberId(Long memberId);
}
