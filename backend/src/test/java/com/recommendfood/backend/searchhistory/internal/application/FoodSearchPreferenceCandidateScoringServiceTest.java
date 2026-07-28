package com.recommendfood.backend.searchhistory.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.recommendfood.backend.searchhistory.FoodSearchPreferenceCandidate;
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

    @Mock
    FoodRecentSelectionPenaltyCalculator penaltyCalculator;

    @Mock
    FoodRecentSelectionQueryService recentSelectionQueryService;

    @DisplayName("검색 선호도 점수에서 최근 선택 감점을 차감한다")
    @Test
    void subtractsRecentSelectionPenaltyFromPreferenceScore() {
        Instant lastSelectedAt = Instant.parse("2026-07-24T12:00:00Z");
        var candidate = new FoodSearchPreferenceCandidate(
                7L,
                "JP",
                "NOODLE",
                Set.of("SPICY")
        );
        List<FoodSearchPreference> preferences = List.of(new FoodSearchPreference(
                FoodSearchPreferenceType.CUISINE_TYPE,
                "JP",
                new BigDecimal("4.5"),
                Instant.parse("2026-07-25T12:00:00Z")
        ));
        given(preferenceQueryService.findPreferences(MEMBER_ID, POLICY_VERSION))
                .willReturn(preferences);
        given(recentSelectionQueryService.findLatestSelections(MEMBER_ID, Set.of(7L)))
                .willReturn(Map.of(7L, lastSelectedAt));
        given(scoreCalculator.calculate(candidate, preferences))
                .willReturn(new BigDecimal("6.0"));
        given(penaltyCalculator.calculate(lastSelectedAt))
                .willReturn(new BigDecimal("10.0"));
        var service = new FoodSearchPreferenceCandidateScoringService(
                preferenceQueryService,
                scoreCalculator,
                penaltyCalculator,
                recentSelectionQueryService,
                new FoodSearchPreferencePolicyProperties(POLICY_VERSION)
        );

        assertThat(service.calculateScores(MEMBER_ID, List.of(candidate)))
                .containsEntry(7L, new BigDecimal("-4.0"));
        verify(preferenceQueryService).findPreferences(MEMBER_ID, POLICY_VERSION);
        verify(recentSelectionQueryService)
                .findLatestSelections(MEMBER_ID, Set.of(7L));
        verify(scoreCalculator).calculate(candidate, preferences);
        verify(penaltyCalculator).calculate(lastSelectedAt);
    }

    @DisplayName("후보가 없으면 회원 선호도를 조회하지 않는다")
    @Test
    void skipsPreferenceLookupWhenCandidatesAreEmpty() {
        var service = new FoodSearchPreferenceCandidateScoringService(
                preferenceQueryService,
                scoreCalculator,
                penaltyCalculator,
                recentSelectionQueryService,
                new FoodSearchPreferencePolicyProperties(POLICY_VERSION)
        );

        assertThat(service.calculateScores(MEMBER_ID, List.of())).isEmpty();
        verifyNoInteractions(
                preferenceQueryService,
                scoreCalculator,
                penaltyCalculator,
                recentSelectionQueryService
        );
    }
}
