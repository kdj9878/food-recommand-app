package com.recommendfood.batch.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobParametersBuilder;
import org.springframework.dao.DataIntegrityViolationException;

import com.recommendfood.batch.repository.FoodSearchPreferenceAggregationRunRepository;
import com.recommendfood.common.domain.searchhistory.FoodSearchPreferenceAggregationRun;
import com.recommendfood.common.domain.searchhistory.FoodSearchPreferenceAggregationRunStatus;

import static org.mockito.Mockito.mock;

class FoodSearchPreferenceAggregationRunListenerTest {

    private static final Instant CALCULATED_AT =
            Instant.parse("2026-07-28T12:00:00Z");
    private static final Instant COMPLETED_AT =
            Instant.parse("2026-07-28T12:10:00Z");

    @Test
    void recordsCompletedJob() {
        FoodSearchPreferenceAggregationRunRepository repository =
                mock(FoodSearchPreferenceAggregationRunRepository.class);
        FoodSearchPreferenceAggregationProperties properties =
                mock(FoodSearchPreferenceAggregationProperties.class);
        when(properties.policyVersion()).thenReturn("v2");
        var listener = new FoodSearchPreferenceAggregationRunListener(
                repository,
                properties,
                Clock.fixed(COMPLETED_AT, ZoneOffset.UTC)
        );

        listener.afterJob(execution(BatchStatus.COMPLETED, true));

        ArgumentCaptor<FoodSearchPreferenceAggregationRun> captor =
                ArgumentCaptor.forClass(
                        FoodSearchPreferenceAggregationRun.class
                );
        verify(repository).saveAndFlush(captor.capture());
        assertThat(captor.getValue().getStatus())
                .isEqualTo(FoodSearchPreferenceAggregationRunStatus.COMPLETED);
        assertThat(captor.getValue().getCalculatedAt())
                .isEqualTo(CALCULATED_AT);
        assertThat(captor.getValue().getCompletedAt())
                .isEqualTo(COMPLETED_AT);
    }

    @Test
    void skipsExecutionWithoutCalculationTime() {
        FoodSearchPreferenceAggregationRunRepository repository =
                mock(FoodSearchPreferenceAggregationRunRepository.class);
        var listener = new FoodSearchPreferenceAggregationRunListener(
                repository,
                mock(FoodSearchPreferenceAggregationProperties.class),
                Clock.fixed(COMPLETED_AT, ZoneOffset.UTC)
        );

        listener.afterJob(execution(BatchStatus.FAILED, false));

        verify(repository, never()).saveAndFlush(any(
                FoodSearchPreferenceAggregationRun.class
        ));
    }

    @Test
    void skipsRepeatedExecutionWithSameStatus() {
        FoodSearchPreferenceAggregationRunRepository repository =
                mock(FoodSearchPreferenceAggregationRunRepository.class);
        FoodSearchPreferenceAggregationRun existing = run(
                COMPLETED_AT.minusSeconds(60),
                FoodSearchPreferenceAggregationRunStatus.COMPLETED
        );
        when(repository.findByPolicyVersionAndCalculatedAt(
                "v2",
                CALCULATED_AT
        )).thenReturn(Optional.of(existing));

        listener(repository).afterJob(execution(BatchStatus.COMPLETED, true));

        verify(repository, never()).saveAndFlush(any(
                FoodSearchPreferenceAggregationRun.class
        ));
        assertThat(existing.getCompletedAt())
                .isEqualTo(COMPLETED_AT.minusSeconds(60));
    }

    @Test
    void updatesExistingExecutionWhenRetryStatusChanges() {
        FoodSearchPreferenceAggregationRunRepository repository =
                mock(FoodSearchPreferenceAggregationRunRepository.class);
        FoodSearchPreferenceAggregationRun existing = run(
                COMPLETED_AT.minusSeconds(60),
                FoodSearchPreferenceAggregationRunStatus.FAILED
        );
        when(repository.findByPolicyVersionAndCalculatedAt(
                "v2",
                CALCULATED_AT
        )).thenReturn(Optional.of(existing));

        listener(repository).afterJob(execution(BatchStatus.COMPLETED, true));

        verify(repository).saveAndFlush(existing);
        assertThat(existing.getStatus())
                .isEqualTo(FoodSearchPreferenceAggregationRunStatus.COMPLETED);
        assertThat(existing.getCompletedAt()).isEqualTo(COMPLETED_AT);
    }

    @Test
    void doesNotDowngradeCompletedExecutionWithLateFailure() {
        FoodSearchPreferenceAggregationRunRepository repository =
                mock(FoodSearchPreferenceAggregationRunRepository.class);
        Instant firstCompletedAt = COMPLETED_AT.minusSeconds(60);
        FoodSearchPreferenceAggregationRun existing = run(
                firstCompletedAt,
                FoodSearchPreferenceAggregationRunStatus.COMPLETED
        );
        when(repository.findByPolicyVersionAndCalculatedAt(
                "v2",
                CALCULATED_AT
        )).thenReturn(Optional.of(existing));

        listener(repository).afterJob(execution(BatchStatus.FAILED, true));

        verify(repository, never()).saveAndFlush(any(
                FoodSearchPreferenceAggregationRun.class
        ));
        assertThat(existing.getStatus())
                .isEqualTo(FoodSearchPreferenceAggregationRunStatus.COMPLETED);
        assertThat(existing.getCompletedAt()).isEqualTo(firstCompletedAt);
    }

    @Test
    void recoversConcurrentInsertConflictByLoadingExistingExecution() {
        FoodSearchPreferenceAggregationRunRepository repository =
                mock(FoodSearchPreferenceAggregationRunRepository.class);
        FoodSearchPreferenceAggregationRun concurrentlySaved = run(
                COMPLETED_AT.minusSeconds(60),
                FoodSearchPreferenceAggregationRunStatus.FAILED
        );
        when(repository.findByPolicyVersionAndCalculatedAt(
                "v2",
                CALCULATED_AT
        )).thenReturn(
                Optional.empty(),
                Optional.of(concurrentlySaved)
        );
        when(repository.saveAndFlush(any(
                FoodSearchPreferenceAggregationRun.class
        ))).thenThrow(new DataIntegrityViolationException("duplicate run"))
                .thenReturn(concurrentlySaved);

        listener(repository).afterJob(execution(BatchStatus.COMPLETED, true));

        verify(repository, times(2)).saveAndFlush(any(
                FoodSearchPreferenceAggregationRun.class
        ));
        assertThat(concurrentlySaved.getStatus())
                .isEqualTo(FoodSearchPreferenceAggregationRunStatus.COMPLETED);
        assertThat(concurrentlySaved.getCompletedAt()).isEqualTo(COMPLETED_AT);
    }

    private FoodSearchPreferenceAggregationRunListener listener(
            FoodSearchPreferenceAggregationRunRepository repository
    ) {
        FoodSearchPreferenceAggregationProperties properties =
                mock(FoodSearchPreferenceAggregationProperties.class);
        when(properties.policyVersion()).thenReturn("v2");
        return new FoodSearchPreferenceAggregationRunListener(
                repository,
                properties,
                Clock.fixed(COMPLETED_AT, ZoneOffset.UTC)
        );
    }

    private FoodSearchPreferenceAggregationRun run(
            Instant completedAt,
            FoodSearchPreferenceAggregationRunStatus status
    ) {
        return FoodSearchPreferenceAggregationRun.create(
                "v2",
                CALCULATED_AT,
                completedAt,
                status
        );
    }

    private JobExecution execution(BatchStatus status, boolean calculatedAt) {
        JobParametersBuilder parameters = new JobParametersBuilder();
        if (calculatedAt) {
            parameters.addString("calculatedAt", CALCULATED_AT.toString());
        }
        JobExecution execution = new JobExecution(1L, parameters.toJobParameters());
        execution.setStatus(status);
        return execution;
    }
}
