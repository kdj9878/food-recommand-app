package com.recommendfood.backend.searchhistory.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class FoodSearchPreferencePolicyPropertiesTest {

    @DisplayName("검색 선호도 점수 정책 버전을 보존한다")
    @Test
    void acceptsPolicyVersion() {
        var properties = new FoodSearchPreferencePolicyProperties("v1");

        assertThat(properties.version()).isEqualTo("v1");
    }

    @DisplayName("공백인 검색 선호도 점수 정책 버전을 거부한다")
    @Test
    void rejectsBlankPolicyVersion() {
        assertThatThrownBy(() -> new FoodSearchPreferencePolicyProperties(" "))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
