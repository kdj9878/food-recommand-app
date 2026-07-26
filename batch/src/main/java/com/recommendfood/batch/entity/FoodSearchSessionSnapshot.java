package com.recommendfood.batch.entity;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.Immutable;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;

/**
 * 선호도 집계 배치가 읽는 음식 검색 세션의 읽기 전용 스냅샷이다.
 */
@Entity
@Immutable
@Table(name = "food_search_sessions")
@Getter
public class FoodSearchSessionSnapshot {

    @Id
    private UUID id;

    @Column(name = "member_id", nullable = false)
    private UUID memberId;

    @Column(name = "normalized_query", nullable = false, length = 100)
    private String normalizedQuery;

    @Column(name = "cuisine_type_codes", nullable = false, length = 500)
    private String cuisineTypeCodes;

    @Column(name = "category_codes", nullable = false, length = 500)
    private String categoryCodes;

    @Column(name = "tag_codes", nullable = false, length = 1000)
    private String tagCodes;

    @Column(name = "searched_at", nullable = false)
    private Instant searchedAt;

    /**
     * JPA에서 사용할 기본 생성자이다.
     */
    protected FoodSearchSessionSnapshot() {
    }
}
