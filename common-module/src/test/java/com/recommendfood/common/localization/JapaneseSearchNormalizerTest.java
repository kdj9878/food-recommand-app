package com.recommendfood.common.localization;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Locale;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;

class JapaneseSearchNormalizerTest {
    @ParameterizedTest
    @CsvSource({
            "寿司, 寿司", "すし, すし", "スシ, すし", "ｽｼ, すし",
            "ガッツリ, がっつり", "ｶﾞｯﾂﾘ, がっつり", "ヴ, ゔ", "ヴ, ゔ", "ｳﾞ, ゔ",
            "ラーメン, らーめん", "パフェ, ぱふぇ", "ァヶヲ, ぁゖを", "ＡＢＣ１２３, abc123",
            "𠮷野家🍣, 𠮷野家🍣", "・ヽヾ, ・ヽヾ", "ラメン, らめん"
    })
    void normalizesJapaneseSearchWithoutGuessingReadings(String input, String expected) {
        assertThat(JapaneseSearchNormalizer.normalize(input)).isEqualTo(expected);
        assertThat(JapaneseSearchNormalizer.normalize(expected)).isEqualTo(expected);
    }

    @ParameterizedTest
    @NullAndEmptySource
    void missingInputIsEmpty(String input) {
        assertThat(JapaneseSearchNormalizer.normalize(input)).isEmpty();
    }

    @Test
    void normalizesUnicodeWhitespaceWithoutTruncation() {
        assertThat(JapaneseSearchNormalizer.normalize("　スシ\t\n\u00a0 RAMEN\u2003"))
                .isEqualTo("すし ramen");
        assertThat(JapaneseSearchNormalizer.normalize("ア".repeat(1000)))
                .isEqualTo("あ".repeat(1000));
    }

    @Test
    void languageTagsAreRegionIndependentAndDistinctFromCuisineCodes() {
        assertThat(ContentLanguage.KOREAN.tag()).isEqualTo("ko");
        assertThat(ContentLanguage.JAPANESE.tag()).isEqualTo("ja");
        assertThat(ContentLanguage.KOREAN.locale()).isEqualTo(Locale.KOREAN);
        assertThat(ContentLanguage.JAPANESE.locale()).isEqualTo(Locale.JAPANESE);
    }
}
