package com.recommendfood.backend.common.localization;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import com.recommendfood.common.localization.ContentLanguage;

class ContentLanguageResolverTest {
    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "ko", "KO-kr", "en-US", "*", "ja;q=0", "ja;q=0,ko;q=0",
            "ko;q=0.9,ja;q=0.5", "ko,ja", "not a language", "ja;q=2", "ja;q=oops",
            "ja;q=0,*;q=1", "ja;q=0,ja-JP;q=1", "ja;q=0,ja-JP;q=0.8,ko;q=0.5"})
    void defaultsOrNegotiatesKorean(String header) {
        assertThat(ContentLanguageResolver.resolve(header)).isEqualTo(ContentLanguage.KOREAN);
    }

    @ParameterizedTest
    @ValueSource(strings = {"ja", "JA", "ja-JP", "ja-Latn-JP", "en-US,ja;q=0.8,ko;q=0.5",
            "ja,ko", "ko;q=0,ja;q=1", "*;q=1,ko;q=0,ja;q=0.5"})
    void negotiatesJapaneseIncludingRegionAndQuality(String header) {
        assertThat(ContentLanguageResolver.resolve(header)).isEqualTo(ContentLanguage.JAPANESE);
    }
}
