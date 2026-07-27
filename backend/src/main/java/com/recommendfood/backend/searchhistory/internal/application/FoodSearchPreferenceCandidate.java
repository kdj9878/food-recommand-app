package com.recommendfood.backend.searchhistory.internal.application;

import static com.recommendfood.common.utils.TextUtils.requireText;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 검색 선호도 점수를 계산할 음식 후보의 속성이다.
 *
 * @param foodId 음식 식별자
 * @param cuisineTypeCode 요리 유형 코드
 * @param categoryCode 카테고리 코드
 * @param tagCodes 태그 코드 집합
 * @param lastSelectedAt 회원이 후보 음식을 마지막으로 선택한 시각, 선택 이력이 없으면 {@code null}
 */
public record FoodSearchPreferenceCandidate(
        long foodId,
        String cuisineTypeCode,
        String categoryCode,
        Set<String> tagCodes,
        Instant lastSelectedAt
) {

    /**
     * 후보 속성을 검증하고 태그 집합을 불변 복사한다.
     *
     * @throws IllegalArgumentException 음식 ID가 양수가 아니거나 코드가 공백인 경우
     * @throws NullPointerException 태그 집합이 {@code null}인 경우
     */
    public FoodSearchPreferenceCandidate {
        if (foodId < 1) {
            throw new IllegalArgumentException("음식 ID는 1 이상이어야 합니다.");
        }
        cuisineTypeCode = requireText(cuisineTypeCode, "요리 유형 코드");
        categoryCode = requireText(categoryCode, "카테고리 코드");
        tagCodes = Set.copyOf(new LinkedHashSet<>(tagCodes));
        if (tagCodes.stream().anyMatch(String::isBlank)) {
            throw new IllegalArgumentException("태그 코드는 공백일 수 없습니다.");
        }
    }
}
