package com.recommendfood.backend.searchhistory.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class FoodSearchPreferenceCachePropertiesTest {

    @DisplayName("1ms 이상의 검색 선호도 캐시 TTL을 허용한다")
    @Test
    void acceptsPositiveTtl() {
        var properties = new FoodSearchPreferenceCacheProperties(Duration.ofMillis(1));

        assertThat(properties.ttl()).isEqualTo(Duration.ofMillis(1));
    }

    @DisplayName("검색 선호도 캐시 TTL이 없거나 1ms 미만이면 거부한다")
    @Test
    void rejectsInvalidTtl() {
        assertThatThrownBy(() -> new FoodSearchPreferenceCacheProperties(null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("검색 선호도 캐시 TTL은 1ms 이상이어야 합니다.");
        assertThatThrownBy(() ->
                new FoodSearchPreferenceCacheProperties(Duration.ZERO))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("검색 선호도 캐시 TTL은 1ms 이상이어야 합니다.");
    }
}
