package com.recommendfood.backend.searchhistory.internal.records;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 확정 음식 검색 저장 요청이다.
 *
 * @param query 사용자가 입력한 검색어
 * @param cuisineTypeCodes 선택한 요리 유형 코드
 * @param categoryCodes 선택한 카테고리 코드
 * @param tagCodes 선택한 태그 코드
 * @param resultCount 검색 결과 개수
 */
public record FoodSearchRecordRequest(
        @Size(max = 100) String query,
        Set<@NotBlank @Size(max = 50) String> cuisineTypeCodes,
        Set<@NotBlank @Size(max = 50) String> categoryCodes,
        Set<@NotBlank @Size(max = 50) String> tagCodes,
        @NotNull @Min(0) Integer resultCount
) {
    /**
     * 누락된 필터 집합을 빈 집합으로 바꾸고 입력 집합의 변경을 차단한다.
     */
    public FoodSearchRecordRequest {
        cuisineTypeCodes = immutableSet(cuisineTypeCodes);
        categoryCodes = immutableSet(categoryCodes);
        tagCodes = immutableSet(tagCodes);
    }

    /**
     * nullable 집합을 불변 집합으로 변환한다.
     *
     * @param values 요청에서 전달된 집합
     * @param <T> 집합 원소 타입
     * @return 입력 순서를 보존하는 불변 집합, 입력이 없으면 빈 집합
     */
    private static <T> Set<T> immutableSet(Set<T> values) {
        if (values == null || values.isEmpty()) {
            return Set.of();
        }
        return Collections.unmodifiableSet(new LinkedHashSet<>(values));
    }
}
