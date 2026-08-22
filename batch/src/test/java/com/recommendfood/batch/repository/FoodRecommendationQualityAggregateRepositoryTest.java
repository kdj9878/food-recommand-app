package com.recommendfood.batch.repository;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;

import com.recommendfood.common.domain.searchhistory.FoodRecommendationQualityAggregate;

@DataJpaTest
class FoodRecommendationQualityAggregateRepositoryTest {

    private static final LocalDate AGGREGATION_DATE = LocalDate.of(2026, 7, 28);
    private static final Instant CALCULATED_AT =
            Instant.parse("2026-07-29T00:10:00Z");

    @Autowired
    FoodRecommendationQualityAggregateRepository repository;

    @DisplayName("같은 집계 일자와 정책 버전의 추천 품질을 중복 저장할 수 없다")
    @Test
    void enforcesAggregationDatePolicyUniqueness() {
        repository.saveAndFlush(aggregate());

        assertThatThrownBy(() -> repository.saveAndFlush(aggregate()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private FoodRecommendationQualityAggregate aggregate() {
        return FoodRecommendationQualityAggregate.create(
                AGGREGATION_DATE,
                "v2",
                10,
                2,
                new BigDecimal("0.20000000"),
                new BigDecimal("1.5000"),
                new BigDecimal("0.80000000"),
                new BigDecimal("0.20000000"),
                CALCULATED_AT
        );
    }
}
