package com.recommendfood.backend.searchhistory.internal.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class FoodSearchSessionTest {

    private static final UUID MEMBER_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final Instant SEARCHED_AT = Instant.parse("2026-07-24T12:00:00Z");

    @DisplayName("검색 조건을 정규화하고 정렬된 코드 목록으로 저장한다")
    @Test
    void normalizesSearchCondition() {
        FoodSearchSession session = FoodSearchSession.create(
                MEMBER_ID,
                "  Spicy   RAMEN  ",
                List.of("KR", "JP", "KR"),
                List.of("NOODLE"),
                List.of("SPICY", "HOT"),
                3,
                SEARCHED_AT
        );

        assertThat(session.getQuery()).isEqualTo("Spicy RAMEN");
        assertThat(session.getId()).isNotNull();
        assertThat(session.isNew()).isTrue();
        assertThat(session.getNormalizedQuery()).isEqualTo("spicy ramen");
        assertThat(session.getCuisineTypeCodes()).isEqualTo("JP,KR");
        assertThat(session.getCategoryCodes()).isEqualTo("NOODLE");
        assertThat(session.getTagCodes()).isEqualTo("HOT,SPICY");
        assertThat(session.getResultCount()).isEqualTo(3);
        assertThat(session.getSearchedAt()).isEqualTo(SEARCHED_AT);
        assertThat(session.getConditionFingerprint()).hasSize(64);
    }

    @DisplayName("코드의 입력 순서와 중복 여부가 달라도 검색 조건 지문은 같다")
    @Test
    void createsDeterministicFingerprint() {
        FoodSearchSession first = createSession(
                "라멘",
                List.of("KR", "JP"),
                List.of("NOODLE"),
                List.of("HOT", "SPICY")
        );
        FoodSearchSession second = createSession(
                "  라멘 ",
                List.of("JP", "KR", "JP"),
                List.of("NOODLE"),
                List.of("SPICY", "HOT")
        );

        assertThat(second.getConditionFingerprint()).isEqualTo(first.getConditionFingerprint());
    }

    @DisplayName("검색어의 대소문자와 Unicode 호환 문자가 달라도 같은 조건으로 정규화한다")
    @Test
    void normalizesCaseAndUnicodeCompatibilityCharacters() {
        FoodSearchSession fullWidth = createSession(
                "ＲＡＭＥＮ",
                null,
                null,
                null
        );
        FoodSearchSession ascii = createSession(
                "ramen",
                List.of(),
                List.of(),
                List.of()
        );

        assertThat(fullWidth.getQuery()).isEqualTo("RAMEN");
        assertThat(fullWidth.getNormalizedQuery()).isEqualTo("ramen");
        assertThat(fullWidth.getCuisineTypeCodes()).isEmpty();
        assertThat(fullWidth.getCategoryCodes()).isEmpty();
        assertThat(fullWidth.getTagCodes()).isEmpty();
        assertThat(fullWidth.getConditionFingerprint()).isEqualTo(ascii.getConditionFingerprint());
    }

    @DisplayName("검색어가 없어도 필터가 있으면 검색 세션을 만들 수 있다")
    @Test
    void createsFilterOnlySearchSession() {
        FoodSearchSession session = createSession(
                null,
                List.of("JP"),
                null,
                Collections.emptyList()
        );

        assertThat(session.getQuery()).isEmpty();
        assertThat(session.getNormalizedQuery()).isEmpty();
        assertThat(session.getCuisineTypeCodes()).isEqualTo("JP");
    }

    @DisplayName("필터 종류의 경계가 다르면 연결 문자열이 비슷해도 검색 조건 지문은 다르다")
    @Test
    void separatesFingerprintComponentsWithLengthPrefixes() {
        FoodSearchSession cuisineTypeCondition = createSession(
                "라멘",
                List.of("JP"),
                List.of(),
                List.of()
        );
        FoodSearchSession categoryCondition = createSession(
                "라멘",
                List.of(),
                List.of("JP"),
                List.of()
        );

        assertThat(cuisineTypeCondition.getConditionFingerprint())
                .isNotEqualTo(categoryCondition.getConditionFingerprint());
    }

    @DisplayName("검색어와 필터가 모두 비어 있으면 검색 세션을 만들 수 없다")
    @Test
    void rejectsEmptyCondition() {
        assertThatThrownBy(() -> createSession("", List.of(), List.of(), List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("검색어 또는 검색 필터가 하나 이상 필요합니다.");
    }

    @DisplayName("검색어가 최대 길이를 초과하면 검색 세션을 만들 수 없다")
    @Test
    void rejectsTooLongQuery() {
        assertThatThrownBy(() -> createSession("가".repeat(101), List.of(), List.of(), List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("검색어는 100자를 초과할 수 없습니다.");
    }

    @DisplayName("필터 코드가 비어 있으면 검색 세션을 만들 수 없다")
    @Test
    void rejectsBlankFilterCode() {
        assertThatThrownBy(() -> createSession("라멘", List.of("  "), List.of(), List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("요리 유형 코드는 비어 있을 수 없습니다.");
    }

    @DisplayName("필터 코드에 직렬화 구분자인 쉼표가 있으면 검색 세션을 만들 수 없다")
    @Test
    void rejectsFilterCodeContainingComma() {
        assertThatThrownBy(() -> createSession("라멘", List.of(), List.of("NOODLE,RICE"), List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("카테고리 코드에는 쉼표를 사용할 수 없습니다.");
    }

    @DisplayName("직렬화된 필터 코드가 저장 가능 길이를 초과하면 검색 세션을 만들 수 없다")
    @Test
    void rejectsTooLongSerializedFilterCodes() {
        List<String> tags = java.util.stream.IntStream.range(0, 251)
                .mapToObj(index -> "T%03d".formatted(index))
                .toList();

        assertThatThrownBy(() -> createSession("라멘", List.of(), List.of(), tags))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("태그 코드 목록이 저장 가능 길이를 초과했습니다.");
    }

    @DisplayName("검색 결과 개수가 음수이면 검색 세션을 만들 수 없다")
    @Test
    void rejectsNegativeResultCount() {
        assertThatThrownBy(() -> FoodSearchSession.create(
                MEMBER_ID,
                "라멘",
                List.of(),
                List.of(),
                List.of(),
                -1,
                SEARCHED_AT
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("검색 결과 개수는 0 이상이어야 합니다.");
    }

    @DisplayName("회원 ID가 없으면 검색 세션을 만들 수 없다")
    @Test
    void rejectsNullMemberId() {
        assertThatThrownBy(() -> FoodSearchSession.create(
                null,
                "라멘",
                List.of(),
                List.of(),
                List.of(),
                0,
                SEARCHED_AT
        ))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("회원 ID가 필요합니다.");
    }

    @DisplayName("검색 시각이 없으면 검색 세션을 만들 수 없다")
    @Test
    void rejectsNullSearchedAt() {
        assertThatThrownBy(() -> FoodSearchSession.create(
                MEMBER_ID,
                "라멘",
                List.of(),
                List.of(),
                List.of(),
                0,
                null
        ))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("검색 시각이 필요합니다.");
    }

    private FoodSearchSession createSession(
            String query,
            java.util.Collection<String> cuisineTypes,
            java.util.Collection<String> categories,
            java.util.Collection<String> tags
    ) {
        return FoodSearchSession.create(
                MEMBER_ID,
                query,
                cuisineTypes,
                categories,
                tags,
                1,
                SEARCHED_AT
        );
    }
}
