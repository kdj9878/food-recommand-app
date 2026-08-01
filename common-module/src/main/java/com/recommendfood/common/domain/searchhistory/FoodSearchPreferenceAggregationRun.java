package com.recommendfood.common.domain.searchhistory;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * 검색 선호도 집계 Job의 정책 버전별 실행 결과
 */
@Entity
@Table(
        name = "food_search_preference_aggregation_runs",
        indexes = {
                @Index(
                        name = "idx_food_search_preference_aggregation_run_retention",
                        columnList = "status, calculated_at"
                ),
                @Index(
                        name = "idx_food_search_preference_aggregation_run_policy_status",
                        columnList = "policy_version, status, calculated_at"
                )
        },
        uniqueConstraints = @UniqueConstraint(
                name = "uk_food_search_preference_aggregation_run",
                columnNames = {"policy_version", "calculated_at"}
        )
)
public class FoodSearchPreferenceAggregationRun {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "policy_version", nullable = false, length = 30)
    private String policyVersion;

    @Column(name = "calculated_at", nullable = false)
    private Instant calculatedAt;

    @Column(name = "completed_at", nullable = false)
    private Instant completedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private FoodSearchPreferenceAggregationRunStatus status;

    protected FoodSearchPreferenceAggregationRun() {
    }

    /**
     * 집계 실행 결과를 생성한다.
     *
     * @param policyVersion 점수 정책 버전
     * @param calculatedAt 집계 계산 기준 시각
     * @param completedAt Job 종료 시각
     * @param status Job 실행 결과
     * @return 집계 실행 결과
     */
    public static FoodSearchPreferenceAggregationRun create(
            String policyVersion,
            Instant calculatedAt,
            Instant completedAt,
            FoodSearchPreferenceAggregationRunStatus status
    ) {
        FoodSearchPreferenceAggregationRun run =
                new FoodSearchPreferenceAggregationRun();
        run.policyVersion = requireText(policyVersion);
        run.calculatedAt = requireNonNull(calculatedAt, "집계 계산 기준 시각");
        run.completedAt = requireNonNull(completedAt, "Job 종료 시각");
        run.status = requireNonNull(status, "Job 실행 결과");
        return run;
    }

    /**
     * 동일한 집계 실행 키의 최종 결과를 갱신한다.
     *
     * <p>실패하거나 중단된 Job을 같은 정책 버전과 계산 기준 시각으로 재실행할 때
     * 기존 행을 유지하면서 최신 종료 결과만 반영한다.</p>
     *
     * @param completedAt 최신 Job 종료 시각
     * @param status 최신 Job 실행 결과
     */
    public void updateResult(
            Instant completedAt,
            FoodSearchPreferenceAggregationRunStatus status
    ) {
        this.completedAt = requireNonNull(completedAt, "Job 종료 시각");
        this.status = requireNonNull(status, "Job 실행 결과");
    }

    public String getPolicyVersion() {
        return policyVersion;
    }

    public Instant getCalculatedAt() {
        return calculatedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public FoodSearchPreferenceAggregationRunStatus getStatus() {
        return status;
    }

    private static String requireText(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("점수 정책 버전이 필요합니다.");
        }
        return value.trim();
    }

    private static <T> T requireNonNull(T value, String name) {
        if (value == null) {
            throw new IllegalArgumentException(name + "이 필요합니다.");
        }
        return value;
    }
}
