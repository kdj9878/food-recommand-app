package com.recommendfood.common.domain.searchhistory;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
import java.util.Collection;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;
import com.recommendfood.common.localization.ContentLanguage;
import com.recommendfood.common.localization.JapaneseSearchNormalizer;

/**
 * 음식 검색 조건을 저장 및 중복 판정에 사용할 결정적인 형태로 정규화한다.
 *
 * <p>검색어는 Unicode NFKC 형식과 단일 공백으로 정규화하고, 필터 코드는 중복을 제거한 뒤
 * 정렬하여 쉼표로 연결한다. 지문은 정규화한 각 조건을 길이 접두사 형식으로 연결한 값의
 * SHA-256 해시이다.</p>
 *
 * @param query 저장용 검색어
 * @param normalizedQuery 중복 판정과 집계에 사용할 정규화된 검색어
 * @param cuisineTypeCodes 정렬하여 직렬화한 요리 유형 코드
 * @param categoryCodes 정렬하여 직렬화한 카테고리 코드
 * @param tagCodes 정렬하여 직렬화한 태그 코드
 * @param fingerprint 전체 검색 조건을 나타내는 SHA-256 지문
 */
public record FoodSearchCondition(
        String query,
        String normalizedQuery,
        String cuisineTypeCodes,
        String categoryCodes,
        String tagCodes,
        String fingerprint
) {
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final int QUERY_MAX_LENGTH = 100;
    private static final int CUISINE_TYPE_CODES_MAX_LENGTH = 500;
    private static final int CATEGORY_CODES_MAX_LENGTH = 500;
    private static final int TAG_CODES_MAX_LENGTH = 1_000;

    /**
     * 입력받은 검색어와 필터를 정규화하여 검색 조건을 생성한다.
     *
     * <p>{@code null}인 검색어와 필터 컬렉션은 빈 조건으로 취급한다. 검색어와 모든 필터가
     * 비어 있거나 검색어 및 직렬화된 코드 목록이 저장 가능 길이를 초과하면 생성하지 않는다.</p>
     *
     * @param query 사용자가 입력한 검색어
     * @param cuisineTypeCodes 선택한 요리 유형 코드
     * @param categoryCodes 선택한 카테고리 코드
     * @param tagCodes 선택한 태그 코드
     * @return 정규화된 검색 조건과 결정적인 검색 조건 지문
     * @throws IllegalArgumentException 검색 조건이 비어 있거나 저장 규칙을 위반한 경우
     */
    public static FoodSearchCondition create(
            String query,
            Collection<String> cuisineTypeCodes,
            Collection<String> categoryCodes,
            Collection<String> tagCodes
    ) {
        return create(query, cuisineTypeCodes, categoryCodes, tagCodes, ContentLanguage.KOREAN);
    }

    /**
     * 저장 및 중복 판정에 사용할 언어별 검색 조건을 생성한다.
     *
     * <p>한국어 지문은 기존 바이트 계약을 유지한다. 일본어는 정규화 후 길이도 검사하며
     * 버전·언어를 포함한 별도 지문을 사용한다.</p>
     *
     * @param query 원본 검색어
     * @param cuisineTypeCodes 요리 유형 코드
     * @param categoryCodes 카테고리 코드
     * @param tagCodes 태그 코드
     * @param language 검색 결과를 조회한 언어. null 불가
     * @return 저장 및 중복 판정에 사용할 조건
     * @throws IllegalArgumentException 검색어·정규화 결과 또는 필터가 저장 계약을 위반한 경우
     * @throws NullPointerException 검색 언어가 없는 경우
     */
    public static FoodSearchCondition create(String query, Collection<String> cuisineTypeCodes,
            Collection<String> categoryCodes, Collection<String> tagCodes, ContentLanguage language) {
        Objects.requireNonNull(language, "검색 언어가 필요합니다.");
        String storedQuery = normalizeWhitespace(query);
        if (storedQuery.length() > QUERY_MAX_LENGTH) {
            throw new IllegalArgumentException("검색어는 100자를 초과할 수 없습니다.");
        }

        String normalizedQuery = language == ContentLanguage.JAPANESE
                ? JapaneseSearchNormalizer.normalize(storedQuery) : storedQuery.toLowerCase(Locale.ROOT);
        if (language == ContentLanguage.JAPANESE && normalizedQuery.length() > QUERY_MAX_LENGTH) {
            throw new IllegalArgumentException("정규화된 검색어는 100자를 초과할 수 없습니다.");
        }
        String serializedCuisineTypes = serializeCodes(
                cuisineTypeCodes,
                "요리 유형",
                CUISINE_TYPE_CODES_MAX_LENGTH
        );
        String serializedCategories = serializeCodes(
                categoryCodes,
                "카테고리",
                CATEGORY_CODES_MAX_LENGTH
        );
        String serializedTags = serializeCodes(tagCodes, "태그", TAG_CODES_MAX_LENGTH);

        if (normalizedQuery.isEmpty()
                && serializedCuisineTypes.isEmpty()
                && serializedCategories.isEmpty()
                && serializedTags.isEmpty()) {
            throw new IllegalArgumentException("검색어 또는 검색 필터가 하나 이상 필요합니다.");
        }

        String fingerprintSource = lengthPrefixed(normalizedQuery)
                + lengthPrefixed(serializedCuisineTypes)
                + lengthPrefixed(serializedCategories)
                + lengthPrefixed(serializedTags);
        if (language == ContentLanguage.JAPANESE) {
            fingerprintSource = lengthPrefixed("japanese-search:v1") + lengthPrefixed(language.tag()) + fingerprintSource;
        }
        return new FoodSearchCondition(
                storedQuery,
                normalizedQuery,
                serializedCuisineTypes,
                serializedCategories,
                serializedTags,
                sha256(fingerprintSource)
        );
    }

    /**
     * 문자열을 Unicode NFKC 형식으로 변환하고 앞뒤 및 연속 공백을 정리한다.
     *
     * @param value 정규화할 문자열. {@code null}이면 빈 문자열로 취급한다.
     * @return 정규화된 문자열
     */
    private static String normalizeWhitespace(String value) {
        String normalized = Normalizer.normalize(
                Objects.requireNonNullElse(value, ""),
                Normalizer.Form.NFKC
        );
        return WHITESPACE.matcher(normalized.trim()).replaceAll(" ");
    }

    /**
     * 코드를 정규화하고 중복 제거 및 오름차순 정렬한 뒤 쉼표로 연결한다.
     *
     * @param codes 직렬화할 코드 컬렉션
     * @param fieldName 예외 메시지에 사용할 필드 명칭
     * @param maxLength 직렬화된 값에 허용할 최대 길이
     * @return 직렬화된 코드 목록. 입력이 없으면 빈 문자열
     * @throws IllegalArgumentException 코드가 유효하지 않거나 최대 길이를 초과한 경우
     */
    private static String serializeCodes(
            Collection<String> codes,
            String fieldName,
            int maxLength
    ) {
        if (codes == null || codes.isEmpty()) {
            return "";
        }
        List<String> normalizedCodes = codes.stream()
                .map(code -> normalizeCode(code, fieldName))
                .distinct()
                .sorted(Comparator.naturalOrder())
                .toList();
        String serialized = String.join(",", normalizedCodes);
        if (serialized.length() > maxLength) {
            throw new IllegalArgumentException(fieldName + " 코드 목록이 저장 가능 길이를 초과했습니다.");
        }
        return serialized;
    }

    /**
     * 개별 필터 코드의 공백과 Unicode 표현을 정규화한다.
     *
     * @param code 정규화할 코드
     * @param fieldName 예외 메시지에 사용할 필드 명칭
     * @return 정규화된 코드
     * @throws IllegalArgumentException 코드가 비어 있거나 직렬화 구분자인 쉼표를 포함한 경우
     */
    private static String normalizeCode(String code, String fieldName) {
        String normalized = normalizeWhitespace(code);
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException(fieldName + " 코드는 비어 있을 수 없습니다.");
        }
        if (normalized.indexOf(',') >= 0) {
            throw new IllegalArgumentException(fieldName + " 코드에는 쉼표를 사용할 수 없습니다.");
        }
        return normalized;
    }

    /**
     * 여러 검색 조건을 모호하지 않게 결합할 수 있도록 문자열 길이를 앞에 붙인다.
     *
     * @param value 길이 접두사를 붙일 값
     * @return {@code 길이:값} 형식의 문자열
     */
    private static String lengthPrefixed(String value) {
        return value.length() + ":" + value;
    }

    /**
     * 문자열의 SHA-256 해시를 소문자 16진수로 반환한다.
     *
     * @param value 해시할 문자열
     * @return 64자리 SHA-256 해시
     * @throws IllegalStateException 런타임에서 SHA-256 알고리즘을 제공하지 않는 경우
     */
    private static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 해시 알고리즘을 사용할 수 없습니다.", exception);
        }
    }
}
