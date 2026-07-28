package com.recommendfood.common.domain.searchhistory;

import static java.util.Objects.requireNonNull;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import org.springframework.data.domain.Persistable;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;

/**
 * 정책 버전별 개인화 추천 품질을 하루 단위로 집계한 결과다.
 */
@Entity
@Table(
        name = "food_recommendation_quality_aggregates",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_food_recommendation_quality_date_policy",
                columnNames = {"aggregation_date", "policy_version"}
        )
)
@Getter
public class FoodRecommendationQualityAggregate implements Persistable<UUID> {

    @Id
    private UUID id;

    @Transient
    private boolean newEntity = true;

    @Column(name = "aggregation_date", nullable = false, updatable = false)
    private LocalDate aggregationDate;

    @Column(name = "policy_version", nullable = false, updatable = false, length = 30)
    private String policyVersion;

    @Column(name = "exposure_count", nullable = false)
    private long exposureCount;

    @Column(name = "selection_count", nullable = false)
    private long selectionCount;

    @Column(name = "selection_rate", nullable = false, precision = 10, scale = 8)
    private BigDecimal selectionRate;

    @Column(name = "average_selected_position", precision = 10, scale = 4)
    private BigDecimal averageSelectedPosition;

    @Column(name = "food_diversity_rate", nullable = false, precision = 10, scale = 8)
    private BigDecimal foodDiversityRate;

    @Column(name = "repeat_exposure_rate", nullable = false, precision = 10, scale = 8)
    private BigDecimal repeatExposureRate;

    @Column(name = "calculated_at", nullable = false)
    private Instant calculatedAt;

    protected FoodRecommendationQualityAggregate() {
    }

    /**
     * 일별 추천 품질 집계 결과를 생성한다.
     */
    public static FoodRecommendationQualityAggregate create(
            LocalDate aggregationDate,
            String policyVersion,
            long exposureCount,
            long selectionCount,
            BigDecimal selectionRate,
            BigDecimal averageSelectedPosition,
            BigDecimal foodDiversityRate,
            BigDecimal repeatExposureRate,
            Instant calculatedAt
    ) {
        FoodRecommendationQualityAggregate aggregate =
                new FoodRecommendationQualityAggregate();
        aggregate.id = UUID.randomUUID();
        aggregate.aggregationDate = requireNonNull(
                aggregationDate,
                "추천 품질 집계 일자가 필요합니다."
        );
        if (policyVersion == null || policyVersion.isBlank()) {
            throw new IllegalArgumentException("검색 점수 정책 버전이 필요합니다.");
        }
        aggregate.policyVersion = policyVersion.strip();
        aggregate.exposureCount = exposureCount;
        aggregate.selectionCount = selectionCount;
        aggregate.selectionRate = requireNonNull(selectionRate);
        aggregate.averageSelectedPosition = averageSelectedPosition;
        aggregate.foodDiversityRate = requireNonNull(foodDiversityRate);
        aggregate.repeatExposureRate = requireNonNull(repeatExposureRate);
        aggregate.calculatedAt = requireNonNull(calculatedAt);
        return aggregate;
    }

    @Override
    public boolean isNew() {
        return newEntity;
    }

    @PostLoad
    @PostPersist
    private void markNotNew() {
        newEntity = false;
    }
}
