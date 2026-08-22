package com.recommendfood.backend.food.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PersonalizedFoodRecommendationPropertiesTest {

    @DisplayName("1 이상의 개인화 추천 후보 배수를 허용한다")
    @Test
    void acceptsPositiveCandidatePoolMultiplier() {
        var properties = new PersonalizedFoodRecommendationProperties(true, true, 5);

        assertThat(properties.enabled()).isTrue();
        assertThat(properties.fallbackEnabled()).isTrue();
        assertThat(properties.candidatePoolMultiplier()).isEqualTo(5);
    }

    @DisplayName("1보다 작은 개인화 추천 후보 배수를 거부한다")
    @Test
    void rejectsNonPositiveCandidatePoolMultiplier() {
        assertThatThrownBy(() ->
                new PersonalizedFoodRecommendationProperties(true, true, 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("개인화 추천 후보 배수는 1 이상이어야 합니다.");
    }
}
