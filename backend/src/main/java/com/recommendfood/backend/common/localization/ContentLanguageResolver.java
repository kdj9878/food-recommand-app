package com.recommendfood.backend.common.localization;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import com.recommendfood.common.localization.ContentLanguage;

/** HTTP 언어 협상을 순수 공통 언어 값으로 변환하는 웹 경계. */
public final class ContentLanguageResolver {
    /** 웹 경계에서 한 번 결정한 요청 언어를 전달하는 내부 속성 키. */
    public static final String REQUEST_ATTRIBUTE = "com.recommendfood.contentLanguage";
    private static final List<Locale> SUPPORTED = Arrays.stream(ContentLanguage.values())
            .map(ContentLanguage::locale).toList();

    private ContentLanguageResolver() {
    }

    /**
     * 표준 lookup으로 q값·지역 태그·명시적 제외를 반영해 지원 언어를 선택한다.
     *
     * <p>동률은 요청 순서를 따르며 헤더 누락·빈 값·형식 오류·일치 없음은 호환 기본값 ko다.
     * wildcard만 있거나 모든 언어가 q=0인 경우도 ko로 반환하고 406은 발생시키지 않는다.</p>
     *
     * @param acceptLanguage 쉼표로 결합한 Accept-Language 헤더. {@code null} 허용
     * @return 협상한 콘텐츠 언어 또는 ko 기본값
     */
    public static ContentLanguage resolve(String acceptLanguage) {
        if (acceptLanguage == null || acceptLanguage.isBlank()) {
            return ContentLanguage.KOREAN;
        }
        Locale matched;
        try {
            matched = Locale.lookup(Locale.LanguageRange.parse(acceptLanguage), SUPPORTED);
        } catch (IllegalArgumentException exception) {
            // 잘못된 언어 헤더로 기존 한국어 클라이언트의 API 사용을 중단하지 않는 호환 정책
            return ContentLanguage.KOREAN;
        }
        return Locale.JAPANESE.equals(matched) ? ContentLanguage.JAPANESE : ContentLanguage.KOREAN;
    }
}
