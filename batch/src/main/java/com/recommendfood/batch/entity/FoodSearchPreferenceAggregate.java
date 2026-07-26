package com.recommendfood.batch.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.UuidGenerator;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;

/**
 * 배치가 계산한 회원의 조건별 음식 검색 선호도 집계 결과이다.
 */
@Entity
@Table(name = "food_search_preference_aggregates")
@Getter
public class FoodSearchPreferenceAggregate {

    @Id
    @GeneratedValue
    @UuidGenerator
    private UUID id;

    @Column(name = "member_id", nullable = false, updatable = false)
    private UUID memberId;

    @Enumerated(EnumType.STRING)
    @Column(name = "preference_type", nullable = false, updatable = false, length = 20)
    private PreferenceType preferenceType;

    @Column(name = "preference_key", nullable = false, updatable = false, length = 100)
    private String preferenceKey;

    @Column(nullable = false, precision = 19, scale = 8)
    private BigDecimal score;

    @Column(name = "policy_version", nullable = false, updatable = false, length = 30)
    private String policyVersion;

    @Column(name = "calculated_at", nullable = false)
    private Instant calculatedAt;

    /**
     * JPA에서 사용할 기본 생성자이다.
     */
    protected FoodSearchPreferenceAggregate() {
    }

    /**
     * 저장 가능한 검색 선호도 집계 결과를 생성한다.
     *
     * @param memberId 회원 식별자
     * @param preferenceType 조건 종류
     * @param preferenceKey 음식 ID 문자열 또는 조건 코드
     * @param score 합산 점수
     * @param policyVersion 점수 정책 버전
     * @param calculatedAt 계산 기준 시각
     * @return 신규 집계 결과
     */
    public static FoodSearchPreferenceAggregate create(
            UUID memberId,
            PreferenceType preferenceType,
            String preferenceKey,
            BigDecimal score,
            String policyVersion,
            Instant calculatedAt
    ) {
        FoodSearchPreferenceAggregate aggregate = new FoodSearchPreferenceAggregate();
        aggregate.memberId = memberId;
        aggregate.preferenceType = preferenceType;
        aggregate.preferenceKey = preferenceKey;
        aggregate.score = score;
        aggregate.policyVersion = policyVersion;
        aggregate.calculatedAt = calculatedAt;
        return aggregate;
    }

    /**
     * 검색 이력 집계 조건 종류이다.
     */
    public enum PreferenceType {
        /**
         * 음식명과 정확히 매핑된 음식.
         */
        FOOD,

        /**
         * 음식의 요리 유형.
         */
        CUISINE_TYPE,

        /**
         * 음식 카테고리.
         */
        CATEGORY,

        /**
         * 음식 태그.
         */
        TAG
    }
}
