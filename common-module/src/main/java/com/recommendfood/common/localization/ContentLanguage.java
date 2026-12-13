package com.recommendfood.common.localization;

import java.util.Locale;

/** 표시 언어와 요리 유형을 구분하는 Backend·Batch 공통 언어 값. */
public enum ContentLanguage {
    KOREAN("ko"),
    JAPANESE("ja");

    private final String tag;

    ContentLanguage(String tag) {
        this.tag = tag;
    }

    /** DB·HTTP에서 사용할 소문자 언어 태그. 지역·요리 유형 코드는 포함하지 않는다. */
    public String tag() {
        return tag;
    }

    /** 표준 언어 협상과 표시 포맷에 사용할 지역 독립 locale. */
    public Locale locale() {
        return Locale.forLanguageTag(tag);
    }
}
