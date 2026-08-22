package com.recommendfood.common.utils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ValidationUtilsTest {

    @DisplayName("양수 값을 그대로 반환한다")
    @Test
    void requirePositiveReturnsPositiveValues() {
        assertThat(ValidationUtils.requirePositive(BigDecimal.ONE, "점수"))
                .isEqualByComparingTo(BigDecimal.ONE);
        assertThat(ValidationUtils.requirePositive(Duration.ofSeconds(1), "기간"))
                .isEqualTo(Duration.ofSeconds(1));
    }

    @DisplayName("0 이하인 값은 양수 검증을 통과하지 못한다")
    @Test
    void requirePositiveRejectsNonPositiveValues() {
        assertThatThrownBy(() -> ValidationUtils.requirePositive(BigDecimal.ZERO, "점수"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("점수: 값은 0보다 커야 합니다.");
        assertThatThrownBy(() -> ValidationUtils.requirePositive((BigDecimal) null, "점수"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("점수: 값은 0보다 커야 합니다.");
        assertThatThrownBy(() -> ValidationUtils.requirePositive(Duration.ZERO, "기간"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("기간: 기간은 0보다 길어야 합니다.");
        assertThatThrownBy(() -> ValidationUtils.requirePositive(Duration.ofSeconds(-1), "기간"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("기간: 기간은 0보다 길어야 합니다.");
        assertThatThrownBy(() -> ValidationUtils.requirePositive((Duration) null, "기간"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("기간: 기간은 0보다 길어야 합니다.");
    }

    @DisplayName("0 이상의 BigDecimal 값을 그대로 반환한다")
    @Test
    void requireNonNegativeReturnsNonNegativeValue() {
        assertThat(ValidationUtils.requireNonNegative(BigDecimal.ZERO, "점수"))
                .isEqualByComparingTo(BigDecimal.ZERO);
    }

    @DisplayName("음수 BigDecimal 값은 검증을 통과하지 못한다")
    @Test
    void requireNonNegativeRejectsNegativeValue() {
        assertThatThrownBy(() -> ValidationUtils.requireNonNegative(
                BigDecimal.ONE.negate(),
                "점수"
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("점수: 값은 0 이상이어야 합니다.");
        assertThatThrownBy(() -> ValidationUtils.requireNonNegative(null, "점수"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("점수: 값은 0 이상이어야 합니다.");
    }

    @DisplayName("비어 있지 않은 컬렉션을 그대로 반환한다")
    @Test
    void requireNotEmptyReturnsCollection() {
        List<String> values = List.of("value");

        assertThat(ValidationUtils.requireNotEmpty(values, "목록")).isSameAs(values);
    }

    @DisplayName("null 또는 빈 컬렉션은 검증을 통과하지 못한다")
    @Test
    void requireNotEmptyRejectsNullOrEmptyCollection() {
        assertThatThrownBy(() -> ValidationUtils.requireNotEmpty(null, "목록"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("목록: 하나 이상의 항목이 필요합니다.");
        assertThatThrownBy(() -> ValidationUtils.requireNotEmpty(List.of(), "목록"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("목록: 하나 이상의 항목이 필요합니다.");
    }
}
