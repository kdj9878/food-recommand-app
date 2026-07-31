package com.recommendfood.batch.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;

import com.recommendfood.common.domain.searchhistory.FoodSearchPreferenceAggregationRun;
import com.recommendfood.common.domain.searchhistory.FoodSearchPreferenceAggregationRunStatus;

@DataJpaTest
class FoodSearchPreferenceAggregationRunRepositoryTest {

    private static final Instant CALCULATED_AT =
            Instant.parse("2026-07-28T12:00:00Z");

    @Autowired
    FoodSearchPreferenceAggregationRunRepository repository;

    @DisplayName("정책 버전과 계산 기준 시각으로 동일한 집계 실행을 조회한다")
    @Test
    void findsRunByIdempotencyKey() {
        repository.saveAndFlush(run("v2", CALCULATED_AT));

        assertThat(repository.findByPolicyVersionAndCalculatedAt(
                "v2",
                CALCULATED_AT
        )).isPresent();
    }

    @DisplayName("동일한 정책 버전과 계산 기준 시각의 중복 저장을 거부한다")
    @Test
    void rejectsDuplicateIdempotencyKey() {
        repository.saveAndFlush(run("v2", CALCULATED_AT));

        assertThatThrownBy(() -> repository.saveAndFlush(
                run("v2", CALCULATED_AT)
        )).isInstanceOf(DataIntegrityViolationException.class);
    }

    private FoodSearchPreferenceAggregationRun run(
            String policyVersion,
            Instant calculatedAt
    ) {
        return FoodSearchPreferenceAggregationRun.create(
                policyVersion,
                calculatedAt,
                calculatedAt.plusSeconds(60),
                FoodSearchPreferenceAggregationRunStatus.COMPLETED
        );
    }
}
