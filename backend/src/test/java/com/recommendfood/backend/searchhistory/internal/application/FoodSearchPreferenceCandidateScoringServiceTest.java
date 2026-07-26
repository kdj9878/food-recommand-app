package com.recommendfood.backend.searchhistory.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.recommendfood.common.domain.searchhistory.FoodSearchPreferenceType;

@ExtendWith(MockitoExtension.class)
class FoodSearchPreferenceCandidateScoringServiceTest {

    private static final UUID MEMBER_ID =
            UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final String POLICY_VERSION = "v1";

    @Mock
    FoodSearchPreferenceQueryService preferenceQueryService;

    @Mock
    FoodSearchPreferenceCandidateScoreCalculator scoreCalculator;

    @DisplayName("회원의 정책 버전별 선호도를 조회해 후보 점수를 계산한다")
    @Test
    void calculatesCandidateScoreWithMemberPreferences() {
        var candidate =
                new FoodSearchPreferenceCandidate(7L, "JP", "NOODLE", Set.of("SPICY"));
        List<FoodSearchPreference> preferences = List.of(new FoodSearchPreference(
                FoodSearchPreferenceType.CUISINE_TYPE,
                "JP",
                new BigDecimal("4.5"),
                Instant.parse("2026-07-25T12:00:00Z")
        ));
        given(preferenceQueryService.findPreferences(MEMBER_ID, POLICY_VERSION))
                .willReturn(preferences);
        given(scoreCalculator.calculate(candidate, preferences))
                .willReturn(new BigDecimal("1.8"));
        var service = new FoodSearchPreferenceCandidateScoringService(
                preferenceQueryService,
                scoreCalculator
        );

        assertThat(service.calculate(MEMBER_ID, POLICY_VERSION, candidate))
                .isEqualByComparingTo("1.8");
        verify(preferenceQueryService).findPreferences(MEMBER_ID, POLICY_VERSION);
        verify(scoreCalculator).calculate(candidate, preferences);
    }
}
