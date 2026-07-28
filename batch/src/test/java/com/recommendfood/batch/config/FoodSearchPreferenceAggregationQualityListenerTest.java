package com.recommendfood.batch.config;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobParametersBuilder;

import com.recommendfood.batch.service.FoodSearchPreferenceAggregationQualityValidator;

import static org.mockito.Mockito.mock;

class FoodSearchPreferenceAggregationQualityListenerTest {

    private static final Instant CALCULATED_AT =
            Instant.parse("2026-07-28T12:00:00Z");

    @DisplayName("활성화된 품질 검증은 성공한 Job의 계산 시각으로 실행한다")
    @Test
    void validatesCompletedJob() {
        FoodSearchPreferenceAggregationQualityValidator validator =
                mock(FoodSearchPreferenceAggregationQualityValidator.class);
        var listener = listener(validator, true);
        JobExecution execution = execution(BatchStatus.COMPLETED);

        listener.afterJob(execution);

        verify(validator).validate(CALCULATED_AT);
    }

    @DisplayName("비활성화되거나 실패한 Job은 품질 검증을 생략한다")
    @Test
    void skipsDisabledOrFailedJob() {
        FoodSearchPreferenceAggregationQualityValidator validator =
                mock(FoodSearchPreferenceAggregationQualityValidator.class);

        listener(validator, false).afterJob(execution(BatchStatus.COMPLETED));
        listener(validator, true).afterJob(execution(BatchStatus.FAILED));

        verify(validator, never()).validate(CALCULATED_AT);
    }

    private FoodSearchPreferenceAggregationQualityListener listener(
            FoodSearchPreferenceAggregationQualityValidator validator,
            boolean enabled
    ) {
        return new FoodSearchPreferenceAggregationQualityListener(
                validator,
                new FoodSearchPreferenceAggregationQualityProperties(
                        enabled,
                        new BigDecimal("0.9"),
                        false
                )
        );
    }

    private JobExecution execution(BatchStatus status) {
        JobExecution execution = new JobExecution(
                1L,
                new JobParametersBuilder()
                        .addString("calculatedAt", CALCULATED_AT.toString())
                        .toJobParameters()
        );
        execution.setStatus(status);
        return execution;
    }
}
