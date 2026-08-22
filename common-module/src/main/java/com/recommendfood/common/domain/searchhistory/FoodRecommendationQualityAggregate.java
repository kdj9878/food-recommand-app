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
import jakarta.persistence.Index;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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
        indexes = @Index(
                name = "idx_food_recommendation_quality_retention",
                columnList = "aggregation_date, policy_version, id"
        ),
        uniqueConstraints = @UniqueConstraint(
                name = "uk_food_recommendation_quality_date_policy_type",
                columnNames = {"aggregation_date", "policy_version", "recommendation_type"}
        )
)
@Getter
public class FoodRecommendationQualityAggregate implements Persistable<UUID> {

    /**
     * 서버가 생성한 추천 품질 집계 식별자
     */
    @Id
    private UUID id;

    /**
     * 애플리케이션 할당 ID를 가진 엔티티의 신규 여부
     */
    @Transient
    private boolean newEntity = true;

    /**
     * 추천 품질을 집계한 UTC 기준 일자
     */
    @Column(name = "aggregation_date", nullable = false, updatable = false)
    private LocalDate aggregationDate;

    /**
     * 집계 대상 추천에 적용된 검색 점수 정책 버전
     */
    @Column(name = "policy_version", nullable = false, updatable = false, length = 30)
    private String policyVersion;

    /** 공통 추천과 개인화 추천을 구분하는 품질 집계 유형 */
    @Enumerated(EnumType.STRING)
    @Column(name = "recommendation_type", nullable = false, updatable = false, length = 20)
    private FoodRecommendationType recommendationType;

    /**
     * 집계 일자에 노출된 추천 음식 항목 수
     */
    @Column(name = "exposure_count", nullable = false)
    private long exposureCount;

    /**
     * 노출 항목 중 회원이 선택한 음식 수
     */
    @Column(name = "selection_count", nullable = false)
    private long selectionCount;

    /**
     * 전체 노출 수 대비 선택 수의 비율
     */
    @Column(name = "selection_rate", nullable = false, precision = 10, scale = 8)
    private BigDecimal selectionRate;

    /**
     * 선택된 음식의 평균 0 기반 노출 위치
     *
     * <p>선택 이벤트가 없는 일자는 {@code null}</p>
     */
    @Column(name = "average_selected_position", precision = 10, scale = 4)
    private BigDecimal averageSelectedPosition;

    /**
     * 전체 노출 수 대비 서로 다른 음식 수의 비율
     */
    @Column(name = "food_diversity_rate", nullable = false, precision = 10, scale = 8)
    private BigDecimal foodDiversityRate;

    /**
     * 음식 다양성 비율을 1에서 뺀 반복 노출 비율
     */
    @Column(name = "repeat_exposure_rate", nullable = false, precision = 10, scale = 8)
    private BigDecimal repeatExposureRate;

    /**
     * 배치가 일별 품질 결과를 계산한 시각
     */
    @Column(name = "calculated_at", nullable = false)
    private Instant calculatedAt;

    protected FoodRecommendationQualityAggregate() {
    }

    /**
     * 일별 추천 품질 집계 결과를 생성한다.
     *
     * @param aggregationDate 추천 품질을 집계한 UTC 기준 일자
     * @param policyVersion 집계 대상 검색 점수 정책 버전
     * @param exposureCount 추천 음식 노출 항목 수
     * @param selectionCount 추천 음식 선택 수
     * @param selectionRate 전체 노출 대비 선택 비율
     * @param averageSelectedPosition 선택된 음식의 평균 0 기반 위치
     * @param foodDiversityRate 전체 노출 대비 서로 다른 음식 비율
     * @param repeatExposureRate 반복 노출 비율
     * @param calculatedAt 배치 계산 시각
     * @return 신규 일별 추천 품질 집계 결과
     * @throws NullPointerException 필수 일자, 비율 또는 계산 시각이 {@code null}인 경우
     * @throws IllegalArgumentException 정책 버전이 비어 있는 경우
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
        return create(
                aggregationDate,
                policyVersion,
                FoodRecommendationType.PERSONALIZED,
                exposureCount,
                selectionCount,
                selectionRate,
                averageSelectedPosition,
                foodDiversityRate,
                repeatExposureRate,
                calculatedAt
        );
    }

    /**
     * 추천 유형별 일별 추천 품질 집계 결과를 생성한다.
     *
     * @param aggregationDate 추천 품질을 집계한 UTC 기준 일자
     * @param policyVersion 집계 대상 검색 점수 정책 버전
     * @param recommendationType 공통 또는 개인화 추천 유형
     * @param exposureCount 추천 음식 노출 항목 수
     * @param selectionCount 추천 음식 선택 수
     * @param selectionRate 전체 노출 대비 선택 비율
     * @param averageSelectedPosition 선택된 음식의 평균 0 기반 위치
     * @param foodDiversityRate 전체 노출 대비 서로 다른 음식 비율
     * @param repeatExposureRate 반복 노출 비율
     * @param calculatedAt 배치 계산 시각
     * @return 신규 추천 유형별 일별 품질 집계 결과
     */
    public static FoodRecommendationQualityAggregate create(
            LocalDate aggregationDate,
            String policyVersion,
            FoodRecommendationType recommendationType,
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
        aggregate.recommendationType = requireNonNull(recommendationType);
        aggregate.exposureCount = exposureCount;
        aggregate.selectionCount = selectionCount;
        aggregate.selectionRate = requireNonNull(selectionRate);
        aggregate.averageSelectedPosition = averageSelectedPosition;
        aggregate.foodDiversityRate = requireNonNull(foodDiversityRate);
        aggregate.repeatExposureRate = requireNonNull(repeatExposureRate);
        aggregate.calculatedAt = requireNonNull(calculatedAt);
        return aggregate;
    }

    /**
     * Spring Data JPA에 현재 엔티티가 신규 저장 대상임을 알린다.
     *
     * @return 아직 영속화되지 않은 엔티티이면 {@code true}
     */
    @Override
    public boolean isNew() {
        return newEntity;
    }

    /**
     * 조회 또는 최초 저장이 완료된 엔티티를 기존 상태로 변경한다.
     */
    @PostLoad
    @PostPersist
    private void markNotNew() {
        newEntity = false;
    }
}
