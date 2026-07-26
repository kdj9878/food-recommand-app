package com.recommendfood.batch.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.math.BigDecimal;
import java.time.Duration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class FoodSearchPreferenceAggregationPropertiesTest {

    @DisplayName("cron과 정책 버전의 앞뒤 공백을 제거한다")
    @Test
    void normalizesTextSettings() {
        FoodSearchPreferenceAggregationProperties properties = properties(
                " 0 0 5 * * * ",
                Duration.ofDays(30),
                Duration.ofDays(90),
                " v1 "
        );

        assertThat(properties.cron()).isEqualTo("0 0 5 * * *");
        assertThat(properties.policyVersion()).isEqualTo("v1");
    }

    @DisplayName("조회 기간은 반감기보다 짧을 수 없다")
    @Test
    void rejectsLookbackShorterThanHalfLife() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> properties(
                        "0 0 5 * * *",
                        Duration.ofDays(30),
                        Duration.ofDays(29),
                        "v1"
                ))
                .withMessage("검색 점수 조회 기간은 반감기보다 짧을 수 없습니다.");
    }

    @DisplayName("정책 버전은 필수이며 30자를 초과할 수 없다")
    @Test
    void rejectsInvalidPolicyVersion() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> properties(
                        "0 0 5 * * *",
                        Duration.ofDays(30),
                        Duration.ofDays(90),
                        " "
                ))
                .withMessage("검색 점수 정책 버전이 필요합니다.");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> properties(
                        "0 0 5 * * *",
                        Duration.ofDays(30),
                        Duration.ofDays(90),
                        "v".repeat(31)
                ))
                .withMessage("검색 점수 정책 버전은 30자를 초과할 수 없습니다.");
    }

    private FoodSearchPreferenceAggregationProperties properties(
            String cron,
            Duration halfLife,
            Duration lookback,
            String policyVersion
    ) {
        return new FoodSearchPreferenceAggregationProperties(
                true,
                cron,
                100,
                BigDecimal.valueOf(4),
                BigDecimal.valueOf(3),
                BigDecimal.valueOf(2),
                BigDecimal.ONE,
                halfLife,
                lookback,
                policyVersion
        );
    }
}
