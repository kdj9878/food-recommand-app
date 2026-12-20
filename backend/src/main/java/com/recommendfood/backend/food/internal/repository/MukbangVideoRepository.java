package com.recommendfood.backend.food.internal.repository;

import java.util.List;
import java.time.Instant;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.recommendfood.common.domain.MukbangVideo;

public interface MukbangVideoRepository extends JpaRepository<MukbangVideo, Long> {

    /** 유효 근거·제한 없음·미차단 및 자동 선별 통과 또는 수동 승인을 페이징 전에 적용한다. */
    @Query("""
            select v from MukbangVideo v where v.food.id = :foodId
              and v.reviewStatus <> 'BLOCKED' and v.youtubeAgeRestriction = 'NOT_RESTRICTED'
              and v.safetyCheckedAt >= :cutoff
              and (v.reviewStatus = 'APPROVED'
                or (v.screeningStatus = 'PASS' and v.strictSearchMatchedAt >= :cutoff))
            """)
    List<MukbangVideo> findPublishableByFoodId(@Param("foodId") Long foodId,
                                            @Param("cutoff") Instant cutoff, Pageable pageable);
}
