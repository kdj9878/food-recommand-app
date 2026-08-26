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
                .hasMessage("foodName: 값은 비어 있을 수 없습니다.");
    }

    @Test

    @DisplayName("공백 문자만 있으면 예외가 발생한다")
    void requireTextThrowsExceptionWhenValueIsBlank() {
        assertThatThrownBy(() -> TextUtils.requireText("   ", "foodName"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("foodName: 값은 비어 있을 수 없습니다.");
    }

    @DisplayName("최대 길이를 초과하면 예외가 발생한다")
    @Test
    void requireMaxLengthRejectsLongText() {
        assertThatThrownBy(() -> TextUtils.requireMaxLength("김치찌개", 2, "음식명"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("음식명: 2자를 초과할 수 없습니다.");
    }

    @DisplayName("최대 길이와 같은 텍스트는 입력값 그대로 반환한다")
    @Test
    void requireMaxLengthReturnsTextAtMaximumLength() {
        String value = "김치찌개";

        assertThat(TextUtils.requireMaxLength(value, 4, "음식명")).isSameAs(value);
    }

    @DisplayName("최대 길이가 음수이면 예외가 발생한다")
    @Test
    void requireMaxLengthRejectsNegativeMaximumLength() {
        assertThatThrownBy(() -> TextUtils.requireMaxLength("김치찌개", -1, "음식명"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("maxLength must not be negative");
    }

    @DisplayName("검증할 텍스트가 null이면 예외가 발생한다")
    @Test
    void requireMaxLengthRejectsNullText() {
        assertThatThrownBy(() -> TextUtils.requireMaxLength(null, 4, "음식명"))
                .isInstanceOf(NullPointerException.class);
    }

    @DisplayName("이미지 파일명에 사용할 영문 소문자 슬러그를 생성한다")
    @Test
    void createsImageSlug() {
        assertThat(TextUtils.imageSlug("  Kimchi Jjigae (Spicy)  "))
                .isEqualTo("kimchi-jjigae-spicy");
    }

    @DisplayName("이미지 슬러그 변환 값이 null이면 예외가 발생한다")
    @Test
    void imageSlugRejectsNullText() {
        assertThatThrownBy(() -> TextUtils.imageSlug(null))
                .isInstanceOf(NullPointerException.class);
    }
}
