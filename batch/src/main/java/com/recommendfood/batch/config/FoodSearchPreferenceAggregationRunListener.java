package com.recommendfood.batch.config;

import java.time.Clock;
import java.time.Instant;

import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobExecutionListener;
import org.springframework.dao.DataIntegrityViolationException;

import com.recommendfood.batch.repository.FoodSearchPreferenceAggregationRunRepository;
import com.recommendfood.common.domain.searchhistory.FoodSearchPreferenceAggregationRun;
import com.recommendfood.common.domain.searchhistory.FoodSearchPreferenceAggregationRunStatus;

/**
 * 검색 선호도 집계 Job의 최종 실행 상태를 저장한다.
 */
public class FoodSearchPreferenceAggregationRunListener
        implements JobExecutionListener {

    private final FoodSearchPreferenceAggregationRunRepository repository;
    private final FoodSearchPreferenceAggregationProperties properties;
    private final Clock clock;

    /**
     * 집계 실행 결과 저장에 필요한 저장소, 정책 설정과 기준 시계를 구성한다.
     *
     * @param repository 집계 실행 결과 저장소
     * @param properties 집계 정책 버전 설정
     * @param clock 완료 시각을 제공하는 시계
     */
    public FoodSearchPreferenceAggregationRunListener(
            FoodSearchPreferenceAggregationRunRepository repository,
            FoodSearchPreferenceAggregationProperties properties,
            Clock clock
    ) {
        this.repository = repository;
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    public void afterJob(JobExecution jobExecution) {
        String calculatedAt =
                jobExecution.getJobParameters().getString("calculatedAt");
        if (calculatedAt == null) {
            return;
        }
        saveIdempotently(
                properties.policyVersion(),
                Instant.parse(calculatedAt),
                clock.instant(),
                toStatus(jobExecution.getStatus())
        );
    }

    /**
     * 동일한 정책 버전과 계산 기준 시각의 실행 상태를 멱등하게 저장한다.
     *
     * <p>같은 상태의 반복 호출은 최초 종료 시각을 보존한다. 실패·중단 후 재실행
     * 결과는 기존 행을 갱신하되 완료 상태는 이후 실패 통지로 강등하지 않는다.
     * 동시 최초 저장 충돌은 유니크 제약 확인 후 기존 행을 재조회해 같은 갱신
     * 규칙을 적용한다.</p>
     */
    private void saveIdempotently(
            String policyVersion,
            Instant calculatedAt,
            Instant completedAt,
            FoodSearchPreferenceAggregationRunStatus status
    ) {
        var existing = repository.findByPolicyVersionAndCalculatedAt(
                policyVersion,
                calculatedAt
        );
        if (existing.isPresent()) {
            updateIfChanged(existing.get(), completedAt, status);
            return;
        }

        try {
            repository.saveAndFlush(FoodSearchPreferenceAggregationRun.create(
                    policyVersion,
                    calculatedAt,
                    completedAt,
                    status
            ));
        } catch (DataIntegrityViolationException conflict) {
            // 조회 이후 다른 실행이 같은 키를 먼저 저장한 경우 기존 행으로 복구한다.
            FoodSearchPreferenceAggregationRun concurrentlySaved = repository
                    .findByPolicyVersionAndCalculatedAt(
                            policyVersion,
                            calculatedAt
                    )
                    .orElseThrow(() -> conflict);
            updateIfChanged(concurrentlySaved, completedAt, status);
        }
    }

    /**
     * 상태가 달라진 재실행만 기존 행에 반영한다.
     */
    private void updateIfChanged(
            FoodSearchPreferenceAggregationRun existing,
            Instant completedAt,
            FoodSearchPreferenceAggregationRunStatus status
    ) {
        if (existing.getStatus() == status
                || existing.getStatus()
                == FoodSearchPreferenceAggregationRunStatus.COMPLETED) {
            // 동일 통지는 최초 종료 시각을 보존하고 완료 결과는 실패로 강등하지 않는다.
            return;
        }
        existing.updateResult(completedAt, status);
        repository.saveAndFlush(existing);
    }

    private FoodSearchPreferenceAggregationRunStatus toStatus(
            BatchStatus status
    ) {
        return switch (status) {
            case COMPLETED -> FoodSearchPreferenceAggregationRunStatus.COMPLETED;
            case FAILED -> FoodSearchPreferenceAggregationRunStatus.FAILED;
            case STOPPED -> FoodSearchPreferenceAggregationRunStatus.STOPPED;
            default -> FoodSearchPreferenceAggregationRunStatus.UNKNOWN;
        };
    }
}
