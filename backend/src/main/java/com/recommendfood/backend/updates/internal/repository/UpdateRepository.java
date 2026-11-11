package com.recommendfood.backend.updates.internal.repository;

import java.time.Instant;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import com.recommendfood.backend.updates.internal.domain.UpdateEntry;

/** 공개 시각과 ID를 묶어 동일 시각의 내역도 누락 없이 조회하는 저장소. */
public interface UpdateRepository extends Repository<UpdateEntry, Long> {
    /** 조회 기준 시각까지 공개된 첫 페이지를 최신순으로 조회한다. */
    @Query("select u from UpdateEntry u where u.publishedAt <= :asOf order by u.publishedAt desc, u.id desc")
    List<UpdateEntry> findPublished(@Param("asOf") Instant asOf, Pageable pageable);

    /** 첫 조회 시각을 유지하며 마지막 항목보다 오래된 내역을 조회한다. */
    @Query("""
            select u from UpdateEntry u where u.publishedAt <= :asOf
              and (u.publishedAt < :before or (u.publishedAt = :before and u.id < :id))
            order by u.publishedAt desc, u.id desc
            """)
    List<UpdateEntry> findBefore(@Param("asOf") Instant asOf, @Param("before") Instant before,
                                @Param("id") long id, Pageable pageable);
}
