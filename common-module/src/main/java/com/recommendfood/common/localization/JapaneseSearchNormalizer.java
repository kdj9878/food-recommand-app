package com.recommendfood.common.localization;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

/** 일본어 이름·별칭·검색어를 같은 비교 값으로 만드는 순수 정규화 함수. */
public final class JapaneseSearchNormalizer {
    private static final Pattern WHITESPACE = Pattern.compile("\\s+", Pattern.UNICODE_CHARACTER_CLASS);

    private JapaneseSearchNormalizer() {
    }

    /**
     * NFKC·공백 정리·소문자화 후 일반 가타카나를 히라가나로 변환한다.
     *
     * <p>표시 원문은 변경하지 않으며 한자 읽기나 장음을 추정하지 않는다. 작은 가나·탁음·장음과
     * 보조 평면 문자는 보존한다. 한국어 검색 조건의 기존 정규화·지문에는 적용하지 않는다.
     * 길이 제한과 빈 별칭 거부는 호출 경계에서 수행하며 결과를 자르지 않는다.</p>
     *
     * @param value 검색어 또는 별칭. {@code null}이면 빈 문자열
     * @return 반복 적용해도 같은 정규화 값
     */
    public static String normalize(String value) {
        String normalized = Normalizer.normalize(Objects.requireNonNullElse(value, ""), Normalizer.Form.NFKC);
        normalized = WHITESPACE.matcher(normalized).replaceAll(" ").strip().toLowerCase(Locale.ROOT);
        StringBuilder result = new StringBuilder(normalized.length());
        normalized.codePoints().forEach(codePoint -> result.appendCodePoint(
                codePoint >= 0x30A1 && codePoint <= 0x30F6 ? codePoint - 0x60 : codePoint
        ));
        return result.toString();
    }
}
