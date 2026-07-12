package com.recommendfood.common.utils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TextUtilsTest {

    @DisplayName("null, 빈 문자열과 공백 문자열은 blank로 판단한다")
    @Test
    void detectsBlankText() {
        assertThat(TextUtils.isBlank(null)).isTrue();
        assertThat(TextUtils.isBlank("")).isTrue();
        assertThat(TextUtils.isBlank("  \t\n")).isTrue();
        assertThat(TextUtils.isBlank(" text ")).isFalse();
    }

    @Test

    @DisplayName("텍스트 앞뒤 공백을 제거해 반환한다")
    void requireTextReturnsTrimmedText() {
        String result = TextUtils.requireText("  김치찌개  ", "foodName");

        assertThat(result).isEqualTo("김치찌개");
    }

    @Test

    @DisplayName("null이면 예외가 발생한다")
    void requireTextThrowsExceptionWhenValueIsNull() {
        assertThatThrownBy(() -> TextUtils.requireText(null, "foodName"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("foodName must not be blank");
    }

    @Test

    @DisplayName("공백 문자만 있으면 예외가 발생한다")
    void requireTextThrowsExceptionWhenValueIsBlank() {
        assertThatThrownBy(() -> TextUtils.requireText("   ", "foodName"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("foodName must not be blank");
    }
}
