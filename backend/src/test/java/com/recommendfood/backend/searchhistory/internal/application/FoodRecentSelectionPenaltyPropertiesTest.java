package com.recommendfood.backend.searchhistory.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Duration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class FoodRecentSelectionPenaltyPropertiesTest {

    @DisplayName("오름차순 시간 구간과 감소하는 감점값을 허용한다")
    @Test
    void acceptsValidPolicy() {
        var properties = properties(
                Duration.ofDays(1),
                Duration.ofDays(7),
                Duration.ofDays(30),
                "10.0",
                "5.0",
                "2.0"
        );

        assertThat(properties.recentThreshold()).isEqualTo(Duration.ofDays(1));
        assertThat(properties.longTermPenalty()).isEqualByComparingTo("2.0");
    }

    @DisplayName("시간 구간이 없거나 양수가 아니면 거부한다")
    @Test
    void rejectsNonPositiveThreshold() {
        assertThatThrownBy(() -> properties(
                null,
                Duration.ofDays(7),
                Duration.ofDays(30),
                "10.0",
                "5.0",
                "2.0"
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("최근 선택 감점 첫 번째 구간은 0보다 커야 합니다.");
        assertThatThrownBy(() -> properties(
                Duration.ofDays(1),
                Duration.ZERO,
                Duration.ofDays(30),
                "10.0",
                "5.0",
                "2.0"
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("최근 선택 감점 두 번째 구간은 0보다 커야 합니다.");
        assertThatThrownBy(() -> properties(
                Duration.ofDays(1),
                Duration.ofDays(7),
                Duration.ofDays(-1),
                "10.0",
                "5.0",
                "2.0"
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("최근 선택 감점 세 번째 구간은 0보다 커야 합니다.");
    }

    @DisplayName("시간 구간이 오름차순이 아니면 거부한다")
    @Test
    void rejectsUnorderedThresholds() {
        assertThatThrownBy(() -> properties(
                Duration.ofDays(7),
                Duration.ofDays(7),
                Duration.ofDays(30),
                "10.0",
                "5.0",
                "2.0"
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("최근 선택 감점 구간은 오름차순이어야 합니다.");
        assertThatThrownBy(() -> properties(
                Duration.ofDays(1),
                Duration.ofDays(30),
                Duration.ofDays(7),
                "10.0",
                "5.0",
                "2.0"
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("최근 선택 감점 구간은 오름차순이어야 합니다.");
    }

    @DisplayName("감점값이 없거나 음수이면 거부한다")
    @Test
    void rejectsNegativePenalty() {
        assertThatThrownBy(() -> properties(
                Duration.ofDays(1),
                Duration.ofDays(7),
                Duration.ofDays(30),
                null,
                "5.0",
                "2.0"
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("최근 선택 첫 번째 감점은 0 이상이어야 합니다.");
        assertThatThrownBy(() -> properties(
                Duration.ofDays(1),
                Duration.ofDays(7),
                Duration.ofDays(30),
                "10.0",
                "-1.0",
                "2.0"
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("최근 선택 두 번째 감점은 0 이상이어야 합니다.");
        assertThatThrownBy(() -> properties(
                Duration.ofDays(1),
                Duration.ofDays(7),
                Duration.ofDays(30),
                "10.0",
                "5.0",
                "-1.0"
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("최근 선택 세 번째 감점은 0 이상이어야 합니다.");
    }

    @DisplayName("시간이 지날수록 감점값이 증가하면 거부한다")
    @Test
    void rejectsIncreasingPenalty() {
        assertThatThrownBy(() -> properties(
                Duration.ofDays(1),
                Duration.ofDays(7),
                Duration.ofDays(30),
                "5.0",
                "10.0",
                "2.0"
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("최근 선택 감점값은 시간 경과에 따라 증가할 수 없습니다.");
        assertThatThrownBy(() -> properties(
                Duration.ofDays(1),
                Duration.ofDays(7),
                Duration.ofDays(30),
                "10.0",
                "2.0",
                "5.0"
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("최근 선택 감점값은 시간 경과에 따라 증가할 수 없습니다.");
    }

    private FoodRecentSelectionPenaltyProperties properties(
            Duration recentThreshold,
            Duration shortTermThreshold,
            Duration longTermThreshold,
            String recentPenalty,
            String shortTermPenalty,
            String longTermPenalty
    ) {
        return new FoodRecentSelectionPenaltyProperties(
                recentThreshold,
                shortTermThreshold,
                longTermThreshold,
                decimal(recentPenalty),
                decimal(shortTermPenalty),
                decimal(longTermPenalty)
        );
    }

    private BigDecimal decimal(String value) {
        return value == null ? null : new BigDecimal(value);
    }
}
