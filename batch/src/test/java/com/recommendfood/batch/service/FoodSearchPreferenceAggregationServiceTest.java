package com.recommendfood.batch.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.recommendfood.batch.config.FoodSearchPreferenceAggregationProperties;
import com.recommendfood.batch.config.FoodSearchBehaviorWeightProperties;
import com.recommendfood.batch.config.FoodSearchRepeatDecayProperties;
import com.recommendfood.batch.config.HistoryUsageConsentBatchProperties;
import com.recommendfood.batch.repository.FoodRepository;
import com.recommendfood.batch.repository.FoodRecommendationExposureEventRepository;
import com.recommendfood.batch.repository.FoodSearchPreferenceAggregateRepository;
import com.recommendfood.batch.repository.FoodSearchSessionBatchRepository;
import com.recommendfood.batch.repository.FoodSelectionEventBatchRepository;
import com.recommendfood.batch.repository.MemberHistoryUsageConsentBatchRepository;
import com.recommendfood.common.domain.Food;
import com.recommendfood.common.domain.searchhistory.FoodRecommendationExposureEvent;
import com.recommendfood.common.domain.searchhistory.FoodSearchPreferenceAggregate;
import com.recommendfood.common.domain.searchhistory.FoodSearchPreferenceType;
import com.recommendfood.common.domain.searchhistory.FoodSearchSession;
import com.recommendfood.common.domain.searchhistory.FoodSelectionEvent;

@ExtendWith(MockitoExtension.class)
class FoodSearchPreferenceAggregationServiceTest {

    private static final UUID MEMBER_ID =
            UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final Instant CALCULATED_AT = Instant.parse("2026-07-26T12:00:00Z");

    @Mock
    FoodSearchSessionBatchRepository sessionRepository;

    @Mock
    FoodSearchPreferenceAggregateRepository aggregateRepository;

    @Mock
    FoodRepository foodRepository;

    @Mock
    FoodSelectionEventBatchRepository selectionRepository;

    @Mock
    FoodRecommendationExposureEventRepository recommendationEventRepository;

    @Mock
    MemberHistoryUsageConsentBatchRepository consentRepository;

    FoodSearchPreferenceAggregationService service;

    @BeforeEach
    void setUp() {
        given(consentRepository.existsByMemberIdAndStateAndPolicyVersion(
                MEMBER_ID,
                "CONSENTED",
                "privacy-v1"
        )).willReturn(true);
        service = new FoodSearchPreferenceAggregationService(
                sessionRepository,
                aggregateRepository,
                foodRepository,
                properties(),
                new FoodSearchRepeatDecayProperties(
                        Duration.ofDays(1),
                        decimal("0.5")
                ),
                new FoodSearchBehaviorWeightProperties(
                        decimal("6.0"),
                        decimal("8.0")
                ),
                selectionRepository,
                recommendationEventRepository,
                consentRepository,
                new HistoryUsageConsentBatchProperties("privacy-v1")
        );
    }

    @DisplayName("미동의 회원은 기존 집계만 삭제하고 새 결과를 계산하지 않는다")
    @Test
    void removesExistingAggregatesForMemberWithoutConsent() {
        given(consentRepository.existsByMemberIdAndStateAndPolicyVersion(
                MEMBER_ID,
                "CONSENTED",
                "privacy-v1"
        )).willReturn(false);

        int aggregateCount = service.aggregate(MEMBER_ID, CALCULATED_AT);

        assertThat(aggregateCount).isZero();
        verify(aggregateRepository).deleteAllAggregationResults(MEMBER_ID);
        verify(sessionRepository, never()).findAggregationTargets(any(), any());
        verify(aggregateRepository, never()).saveAll(any());
    }

    @DisplayName("집계 계산 도중 동의를 철회하면 계산 결과를 저장하지 않는다")
    @Test
    void preventsSavingWhenConsentIsWithdrawnDuringAggregation() {
        given(consentRepository.existsByMemberIdAndStateAndPolicyVersion(
                MEMBER_ID,
                "CONSENTED",
                "privacy-v1"
        )).willReturn(true, false);
        FoodSearchSession session = session(
                "라멘",
                "JP",
                "NOODLE",
                "HOT",
                CALCULATED_AT
        );
        given(sessionRepository.findAggregationTargets(any(), any()))
                .willReturn(List.of(session));

        int aggregateCount = service.aggregate(MEMBER_ID, CALCULATED_AT);

        assertThat(aggregateCount).isZero();
        verify(aggregateRepository).deleteAllAggregationResults(MEMBER_ID);
        verify(aggregateRepository, never()).saveAll(any());
    }

    @DisplayName("회원 검색 세션을 조건별 최근성 점수로 집계하고 이전 결과를 교체한다")
    @Test
    void aggregatesMemberSearchPreferences() {
        FoodSearchSession current = session(
                "라멘",
                "JP,KR",
                "NOODLE",
                "HOT",
                CALCULATED_AT
        );
        FoodSearchSession old = session(
                "라멘",
                "JP",
                "NOODLE",
                "HOT",
                CALCULATED_AT.minus(Duration.ofDays(30))
        );
        given(sessionRepository.findAggregationTargets(
                MEMBER_ID,
                CALCULATED_AT.minus(Duration.ofDays(90))
        )).willReturn(List.of(current, old));
        Food food = mock(Food.class);
        given(food.getName()).willReturn("라멘");
        given(food.getId()).willReturn(10L);
        given(foodRepository.findAllByNormalizedNameIn(java.util.Set.of("라멘")))
                .willReturn(List.of(food));

        int aggregateCount = service.aggregate(MEMBER_ID, CALCULATED_AT);

        assertThat(aggregateCount).isEqualTo(5);
        assertThat(savedAggregates())
                .extracting(
                        FoodSearchPreferenceAggregate::getPreferenceType,
                        FoodSearchPreferenceAggregate::getPreferenceKey,
                        FoodSearchPreferenceAggregate::getScore
                )
                .containsExactlyInAnyOrder(
                        tuple(FoodSearchPreferenceType.FOOD, "10", decimal("6.00000000")),
                        tuple(FoodSearchPreferenceType.CUISINE_TYPE, "JP", decimal("4.50000000")),
                        tuple(FoodSearchPreferenceType.CUISINE_TYPE, "KR", decimal("3.00000000")),
                        tuple(FoodSearchPreferenceType.CATEGORY, "NOODLE", decimal("3.00000000")),
                        tuple(FoodSearchPreferenceType.TAG, "HOT", decimal("1.50000000"))
                );
        InOrder order = inOrder(aggregateRepository);
        order.verify(aggregateRepository).deleteAggregationResults(MEMBER_ID, "v1");
        order.verify(aggregateRepository).saveAll(any());
    }

    @DisplayName("조회 기간 안의 검색이 없으면 기존 집계만 제거한다")
    @Test
    void clearsAggregatesWhenNoSessionsRemain() {
        given(sessionRepository.findAggregationTargets(
                MEMBER_ID,
                CALCULATED_AT.minus(Duration.ofDays(90))
        )).willReturn(List.of());

        int aggregateCount = service.aggregate(MEMBER_ID, CALCULATED_AT);

        assertThat(aggregateCount).isZero();
        assertThat(savedAggregates()).isEmpty();
        verify(aggregateRepository).deleteAggregationResults(MEMBER_ID, "v1");
    }

    @DisplayName("빈 조건은 건너뛰고 미래 검색 시각은 경과 0일로 보정한다")
    @Test
    void skipsEmptyConditionsAndClampsFutureSearchTime() {
        FoodSearchSession future = session(
                "",
                "JP",
                "",
                "",
                CALCULATED_AT.plus(Duration.ofDays(1))
        );
        given(sessionRepository.findAggregationTargets(
                MEMBER_ID,
                CALCULATED_AT.minus(Duration.ofDays(90))
        )).willReturn(List.of(future));

        service.aggregate(MEMBER_ID, CALCULATED_AT);

        assertThat(savedAggregates())
                .singleElement()
                .satisfies(aggregate -> {
                    assertThat(aggregate.getPreferenceType())
                            .isEqualTo(FoodSearchPreferenceType.CUISINE_TYPE);
                    assertThat(aggregate.getPreferenceKey()).isEqualTo("JP");
                    assertThat(aggregate.getScore())
                            .isEqualByComparingTo("3.00000000");
                });
    }

    @DisplayName("조회 기간을 초과한 방어적 입력의 기여 점수는 0으로 계산한다")
    @Test
    void returnsZeroContributionForUnexpectedExpiredSession() {
        FoodSearchSession expired = session(
                "",
                "",
                "",
                "HOT",
                CALCULATED_AT.minus(Duration.ofDays(90)).minusNanos(1)
        );
        given(sessionRepository.findAggregationTargets(
                MEMBER_ID,
                CALCULATED_AT.minus(Duration.ofDays(90))
        )).willReturn(List.of(expired));

        service.aggregate(MEMBER_ID, CALCULATED_AT);

        assertThat(savedAggregates())
                .singleElement()
                .extracting(FoodSearchPreferenceAggregate::getScore)
                .isEqualTo(decimal("0.00000000"));
    }

    @DisplayName("시간 창 안의 동일 조건 반복 검색은 횟수에 따라 기여도를 감쇠한다")
    @Test
    void decaysRepeatedSearchContribution() {
        FoodSearchSession first = session(
                "",
                "JP",
                "",
                "",
                CALCULATED_AT.minus(Duration.ofHours(2))
        );
        FoodSearchSession second = session(
                "",
                "JP",
                "",
                "",
                CALCULATED_AT.minus(Duration.ofHours(1))
        );
        given(sessionRepository.findAggregationTargets(
                MEMBER_ID,
                CALCULATED_AT.minus(Duration.ofDays(90))
        )).willReturn(List.of(first, second));

        service.aggregate(MEMBER_ID, CALCULATED_AT);

        double firstWeight = Math.pow(0.5, 2.0 / (30 * 24));
        double secondWeight = Math.pow(0.5, 1.0 / (30 * 24));
        BigDecimal expected = decimal("3.0")
                .multiply(BigDecimal.valueOf(firstWeight))
                .add(decimal("3.0")
                        .multiply(BigDecimal.valueOf(secondWeight))
                        .multiply(decimal("0.5")))
                .setScale(8, java.math.RoundingMode.HALF_UP);
        assertThat(savedAggregates())
                .singleElement()
                .extracting(FoodSearchPreferenceAggregate::getScore)
                .isEqualTo(expected);
    }

    @DisplayName("검색 결과 선택과 추천 결과 선택 행동을 음식 선호도 점수에 반영한다")
    @Test
    void addsSelectionBehaviorScores() {
        given(sessionRepository.findAggregationTargets(
                MEMBER_ID,
                CALCULATED_AT.minus(Duration.ofDays(90))
        )).willReturn(List.of());
        FoodSelectionEvent searchSelection = mock(FoodSelectionEvent.class);
        given(searchSelection.getFoodId()).willReturn(10L);
        given(searchSelection.getOccurredAt()).willReturn(CALCULATED_AT);
        given(selectionRepository
                .findAllByMemberIdAndOccurredAtGreaterThanEqualOrderByOccurredAtAscIdAsc(
                        MEMBER_ID,
                        CALCULATED_AT.minus(Duration.ofDays(90))
                )).willReturn(List.of(searchSelection));
        FoodRecommendationExposureEvent recommendationSelection =
                mock(FoodRecommendationExposureEvent.class);
        given(recommendationSelection.getFoodId()).willReturn(10L);
        given(recommendationSelection.getSelectedAt()).willReturn(CALCULATED_AT);
        given(recommendationEventRepository
                .findAllByMemberIdAndSelectedAtGreaterThanEqualOrderBySelectedAtAscIdAsc(
                        MEMBER_ID,
                        CALCULATED_AT.minus(Duration.ofDays(90))
                )).willReturn(List.of(recommendationSelection));

        service.aggregate(MEMBER_ID, CALCULATED_AT);

        assertThat(savedAggregates())
                .singleElement()
                .satisfies(aggregate -> {
                    assertThat(aggregate.getPreferenceType())
                            .isEqualTo(FoodSearchPreferenceType.FOOD);
                    assertThat(aggregate.getPreferenceKey()).isEqualTo("10");
                    assertThat(aggregate.getScore())
                            .isEqualByComparingTo("14.00000000");
                });
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private List<FoodSearchPreferenceAggregate> savedAggregates() {
        ArgumentCaptor<Iterable> captor = ArgumentCaptor.forClass(Iterable.class);
        verify(aggregateRepository).saveAll(captor.capture());
        List<FoodSearchPreferenceAggregate> saved = new ArrayList<>();
        captor.getValue().forEach(value ->
                saved.add((FoodSearchPreferenceAggregate) value)
        );
        return saved;
    }

    @Test
    void identicalQueriesInDifferentLanguagesResolveToTheirOwnFoodIds() {
        var ko = session("ramen", "", "", "", CALCULATED_AT);
        var ja = session("ramen", "", "", "", CALCULATED_AT);
        given(ja.getQueryLocale()).willReturn("ja");
        Food korean = mock(Food.class);
        given(korean.getName()).willReturn("ramen");
        given(korean.getId()).willReturn(11L);
        given(sessionRepository.findAggregationTargets(any(), any())).willReturn(List.of(ko, ja));
        given(foodRepository.findAllByNormalizedNameIn(any())).willReturn(List.of(korean));
        var japanese = japaneseName("ramen", 22L);
        given(foodRepository.findJapaneseNamesIn(any())).willReturn(List.of(japanese));
        assertThat(service.aggregate(MEMBER_ID, CALCULATED_AT)).isEqualTo(2);
        assertThat(savedAggregates()).extracting(FoodSearchPreferenceAggregate::getPreferenceKey).containsExactlyInAnyOrder("11", "22");
    }

    @Test
    void ambiguousAndPartialJapaneseNamesDoNotChooseAnArbitraryFood() {
        var ambiguous = session("すし", "", "", "", CALCULATED_AT);
        var unique = session("すじ", "", "", "", CALCULATED_AT);
        var partial = session("す", "", "", "", CALCULATED_AT);
        var empty = session("", "", "", "", CALCULATED_AT);
        for (var session : List.of(ambiguous, unique, partial, empty)) given(session.getQueryLocale()).willReturn("ja");
        given(sessionRepository.findAggregationTargets(any(), any())).willReturn(List.of(ambiguous, unique, partial, empty));
        var matches = List.of(japaneseName("すし", 1L), japaneseName("すし", 2L), japaneseName("すじ", 3L));
        given(foodRepository.findJapaneseNamesIn(any())).willReturn(matches);
        assertThat(service.aggregate(MEMBER_ID, CALCULATED_AT)).isEqualTo(1);
        assertThat(savedAggregates()).extracting(FoodSearchPreferenceAggregate::getPreferenceKey).containsExactly("3");
        verify(foodRepository, never()).findAllByNormalizedNameIn(any());
    }

    private FoodRepository.JapaneseNameMatch japaneseName(String term, long id) {
        var match = mock(FoodRepository.JapaneseNameMatch.class);
        given(match.getNormalizedTerm()).willReturn(term);
        given(match.getFoodId()).willReturn(id);
        return match;
    }

    private FoodSearchSession session(
            String query,
            String cuisineTypeCodes,
            String categoryCodes,
            String tagCodes,
            Instant searchedAt
    ) {
        FoodSearchSession session = mock(FoodSearchSession.class);
        given(session.getQueryLocale()).willReturn("ko");
        given(session.getNormalizedQuery()).willReturn(query);
        given(session.getCuisineTypeCodes()).willReturn(cuisineTypeCodes);
        given(session.getCategoryCodes()).willReturn(categoryCodes);
        given(session.getTagCodes()).willReturn(tagCodes);
        given(session.getSearchedAt()).willReturn(searchedAt);
        return session;
    }

    private FoodSearchPreferenceAggregationProperties properties() {
        return new FoodSearchPreferenceAggregationProperties(
                true,
                "0 0 5 * * *",
                100,
                decimal("4.0"),
                decimal("3.0"),
                decimal("2.0"),
                decimal("1.0"),
                Duration.ofDays(30),
                Duration.ofDays(90),
                "v1"
        );
    }

    private static BigDecimal decimal(String value) {
        return new BigDecimal(value);
    }
}
