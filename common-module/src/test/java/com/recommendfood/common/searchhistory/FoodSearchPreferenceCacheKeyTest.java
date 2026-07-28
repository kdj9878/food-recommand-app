package com.recommendfood.common.searchhistory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class FoodSearchPreferenceCacheKeyTest {

    private static final UUID MEMBER_ID =
            UUID.fromString("11111111-1111-1111-1111-111111111111");

    @DisplayName("회원과 정책 버전으로 검색 선호도 캐시 키를 생성한다")
    @Test
    void createsCacheKey() {
        assertThat(FoodSearchPreferenceCacheKey.of(MEMBER_ID, "v1"))
                .isEqualTo("food-search:preference:" + MEMBER_ID + ":v1");
    }

    @DisplayName("회원 ID나 정책 버전이 없으면 캐시 키를 생성할 수 없다")
    @Test
    void rejectsMissingKeyComponents() {
        assertThatThrownBy(() -> FoodSearchPreferenceCacheKey.of(null, "v1"))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("회원 ID가 필요합니다.");
        assertThatThrownBy(() -> FoodSearchPreferenceCacheKey.of(MEMBER_ID, " "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("검색 점수 정책 버전이 필요합니다.");
    }
}
