package com.recommendfood.backend.searchhistory.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.recommendfood.backend.food.FoodCatalog;
import com.recommendfood.backend.searchhistory.internal.domain.FoodSearchPreferenceAggregate;
import com.recommendfood.backend.searchhistory.internal.domain.FoodSearchPreferenceType;
import com.recommendfood.backend.searchhistory.internal.domain.FoodSearchSession;
import com.recommendfood.backend.searchhistory.internal.repository.FoodSearchPreferenceAggregateRepository;
import com.recommendfood.backend.searchhistory.internal.repository.FoodSearchSessionRepository;

@ExtendWith(MockitoExtension.class)
class FoodSearchPreferenceAggregationServiceTest {

    private static final UUID MEMBER_ID =
            UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final Instant NOW = Instant.parse("2026-07-26T12:00:00Z");
    private static final String POLICY_VERSION = "v1";

    @Mock
    FoodSearchSessionRepository sessionRepository;

    @Mock
    FoodSearchPreferenceAggregateRepository aggregateRepository;

    @Mock
    FoodCatalog foodCatalog;

    FoodSearchPreferenceAggregationService service;

    @BeforeEach
    void setUp() {
        FoodSearchScoringProperties properties = properties();
        service = new FoodSearchPreferenceAggregationService(
                sessionRepository,
                aggregateRepository,
                foodCatalog,
                new FoodSearchRecencyScoreCalculator(properties),
                properties,
                Clock.fixed(NOW, ZoneOffset.UTC)
        );
    }

    @DisplayName("회원의 검색 세션을 음식과 필터 조건별 최근성 점수로 집계한다")
    @Test
    void aggregatesMemberSearchPreferences() {
        List<FoodSearchSession> sessions = List.of(
                session(
                        "라멘",
                        Set.of("JP", "KR"),
                        Set.of("NOODLE"),
                        Set.of("HOT"),
                        NOW
                ),
                session(
                        "라멘",
                        Set.of("JP"),
                        Set.of("NOODLE"),
                        Set.of("HOT"),
                        NOW.minus(Duration.ofDays(30))
                ),
                session(
                        "없는 음식",
                        Set.of(),
                        Set.of(),
                        Set.of("COLD"),
                        NOW
                )
        );
        given(sessionRepository.findAggregationTargets(
                MEMBER_ID,
                NOW.minus(Duration.ofDays(90))
        )).willReturn(sessions);
        given(foodCatalog.findFoodIdsByExactNames(Set.of("라멘", "없는 음식")))
                .willReturn(Map.of("라멘", 10L));

        FoodSearchPreferenceAggregationResult result = service.aggregate(MEMBER_ID);

        List<FoodSearchPreferenceAggregate> savedAggregates = savedAggregates();
        assertThat(savedAggregates)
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
                        tuple(FoodSearchPreferenceType.TAG, "HOT", decimal("1.50000000")),
                        tuple(FoodSearchPreferenceType.TAG, "COLD", decimal("1.00000000"))
                );
        assertThat(savedAggregates)
                .allSatisfy(aggregate -> {
                    assertThat(aggregate.getMemberId()).isEqualTo(MEMBER_ID);
                    assertThat(aggregate.getPolicyVersion()).isEqualTo(POLICY_VERSION);
                    assertThat(aggregate.getCalculatedAt()).isEqualTo(NOW);
                });
        assertThat(result).isEqualTo(new FoodSearchPreferenceAggregationResult(
                3,
                6,
                NOW,
                POLICY_VERSION
        ));
        InOrder persistenceOrder = inOrder(aggregateRepository);
        persistenceOrder.verify(aggregateRepository)
                .deleteAggregationResults(MEMBER_ID, POLICY_VERSION);
        persistenceOrder.verify(aggregateRepository).saveAll(any());
    }

    @DisplayName("검색 세션이 없으면 기존 정책 버전의 집계를 삭제하고 빈 결과를 저장한다")
    @Test
    void clearsPreviousAggregatesWhenNoSessionsRemain() {
        given(sessionRepository.findAggregationTargets(
                MEMBER_ID,
                NOW.minus(Duration.ofDays(90))
        )).willReturn(List.of());

        FoodSearchPreferenceAggregationResult result = service.aggregate(MEMBER_ID);

        verify(foodCatalog, never()).findFoodIdsByExactNames(any());
        verify(aggregateRepository).deleteAggregationResults(MEMBER_ID, POLICY_VERSION);
        List<FoodSearchPreferenceAggregate> savedAggregates = savedAggregates();
        assertThat(savedAggregates).isEmpty();
        assertThat(result.processedSessionCount()).isZero();
        assertThat(result.aggregateCount()).isZero();
    }

    @DisplayName("집계 대상 회원 ID는 null일 수 없다")
    @Test
    void rejectsNullMemberId() {
        assertThatNullPointerException()
                .isThrownBy(() -> service.aggregate(null))
                .withMessage("회원 ID가 필요합니다.");

        verify(sessionRepository, never()).findAggregationTargets(any(), any());
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private List<FoodSearchPreferenceAggregate> savedAggregates() {
        ArgumentCaptor<Iterable> captor = ArgumentCaptor.forClass(Iterable.class);
        verify(aggregateRepository).saveAll(captor.capture());
        List<FoodSearchPreferenceAggregate> aggregates = new ArrayList<>();
        captor.getValue().forEach(value ->
                aggregates.add((FoodSearchPreferenceAggregate) value)
        );
        return aggregates;
    }

    private FoodSearchSession session(
            String query,
            Set<String> cuisineTypeCodes,
            Set<String> categoryCodes,
            Set<String> tagCodes,
            Instant searchedAt
    ) {
        return FoodSearchSession.create(
                MEMBER_ID,
                query,
                cuisineTypeCodes,
                categoryCodes,
                tagCodes,
                5,
                searchedAt
        );
    }

    private FoodSearchScoringProperties properties() {
        return new FoodSearchScoringProperties(
                decimal("4.0"),
                decimal("3.0"),
                decimal("2.0"),
                decimal("1.0"),
                Duration.ofDays(30),
                Duration.ofDays(90),
                POLICY_VERSION
        );
    }

    private static BigDecimal decimal(String value) {
        return new BigDecimal(value);
    }
}
