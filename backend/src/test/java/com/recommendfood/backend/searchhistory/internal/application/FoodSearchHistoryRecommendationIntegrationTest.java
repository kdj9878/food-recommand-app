package com.recommendfood.backend.searchhistory.internal.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import com.recommendfood.backend.searchhistory.FoodSearchPreferenceCandidate;
import com.recommendfood.backend.searchhistory.FoodSearchPreferenceScoreProvider;
import com.recommendfood.common.domain.searchhistory.FoodSearchPreferenceAggregate;
import com.recommendfood.common.domain.searchhistory.FoodSearchPreferenceType;
import com.recommendfood.common.domain.searchhistory.FoodSelectionEvent;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

@DataJpaTest
@Import({
        FoodSearchPreferenceQueryService.class,
        FoodSearchPreferenceCandidateScoreCalculator.class,
        FoodRecentSelectionPenaltyCalculator.class,
        FoodRecentSelectionQueryService.class,
        FoodSearchPreferenceCandidateScoringService.class,
        FoodSearchHistoryRecommendationIntegrationTest.Config.class
})
class FoodSearchHistoryRecommendationIntegrationTest {

    private static final UUID MEMBER_ID =
            UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID SESSION_ID =
            UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final Instant NOW = Instant.parse("2026-07-28T12:00:00Z");
    private static final String POLICY_VERSION = "v1";

    @Autowired
    TestEntityManager entityManager;

    @Autowired
    FoodSearchPreferenceScoreProvider scoreProvider;

    @Autowired
    InMemoryPreferenceCache preferenceCache;

    @BeforeEach
    void clearCache() {
        preferenceCache.clear();
    }

    @DisplayName("DB 검색 선호도와 최근 선택 이벤트를 함께 반영해 후보별 최종 점수를 계산한다")
    @Test
    void calculatesRecommendationScoresFromPersistedHistory() {
        persistPreference(
                FoodSearchPreferenceType.CUISINE_TYPE,
                "JP",
                "10.00000000"
        );
        persistPreference(
                FoodSearchPreferenceType.TAG,
                "SPICY",
                "5.00000000"
        );
        persistSelection(10L, NOW.minus(Duration.ofHours(12)));

        var recentlySelected = candidate(10L);
        var notSelected = candidate(20L);

        Map<Long, BigDecimal> scores = scoreProvider.calculateScores(
                MEMBER_ID,
                List.of(recentlySelected, notSelected)
        );

        assertThat(scores.get(10L)).isEqualByComparingTo("-5.0");
        assertThat(scores.get(20L)).isEqualByComparingTo("5.0");
        assertThat(preferenceCache.putCount()).isEqualTo(1);
    }

    @DisplayName("최초 DB 조회로 적재한 검색 선호도 캐시는 다음 점수 계산에서 재사용한다")
    @Test
    void reusesCachedPreferencesAfterCacheMiss() {
        FoodSearchPreferenceAggregate aggregate = persistPreference(
                FoodSearchPreferenceType.CUISINE_TYPE,
                "JP",
                "10.00000000"
        );
        var candidate = candidate(20L);

        assertThat(scoreProvider.calculateScores(MEMBER_ID, List.of(candidate)).get(20L))
                .isEqualByComparingTo("4.0");
        entityManager.remove(aggregate);
        entityManager.flush();

        assertThat(scoreProvider.calculateScores(MEMBER_ID, List.of(candidate)).get(20L))
                .isEqualByComparingTo("4.0");
        assertThat(preferenceCache.findCount()).isEqualTo(2);
        assertThat(preferenceCache.putCount()).isEqualTo(1);
    }

    @DisplayName("검색 선호도가 없어도 최근 선택 이벤트는 후보 감점에 반영한다")
    @Test
    void appliesRecentSelectionPenaltyWithoutPreferences() {
        persistSelection(10L, NOW.minus(Duration.ofDays(3)));

        Map<Long, BigDecimal> scores = scoreProvider.calculateScores(
                MEMBER_ID,
                List.of(candidate(10L), candidate(20L))
        );

        assertThat(scores.get(10L)).isEqualByComparingTo("-5.0");
        assertThat(scores.get(20L)).isEqualByComparingTo("0");
    }

    private FoodSearchPreferenceAggregate persistPreference(
            FoodSearchPreferenceType type,
            String key,
            String score
    ) {
        return entityManager.persistAndFlush(FoodSearchPreferenceAggregate.create(
                MEMBER_ID,
                type,
                key,
                new BigDecimal(score),
                POLICY_VERSION,
                NOW.minus(Duration.ofHours(1))
        ));
    }

    private void persistSelection(long foodId, Instant occurredAt) {
        entityManager.persistAndFlush(FoodSelectionEvent.create(
                MEMBER_ID,
                UUID.randomUUID(),
                SESSION_ID,
                foodId,
                0,
                occurredAt
        ));
    }

    private FoodSearchPreferenceCandidate candidate(long foodId) {
        return new FoodSearchPreferenceCandidate(
                foodId,
                "JP",
                "NOODLE",
                Set.of("SPICY")
        );
    }

    @TestConfiguration
    static class Config {

        @Bean
        Clock clock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }

        @Bean
        FoodSearchPreferenceCandidateScoringProperties scoringProperties() {
            return new FoodSearchPreferenceCandidateScoringProperties(
                    new BigDecimal("0.1"),
                    new BigDecimal("0.4"),
                    new BigDecimal("0.3"),
                    new BigDecimal("0.2")
            );
        }

        @Bean
        FoodRecentSelectionPenaltyProperties penaltyProperties() {
            return new FoodRecentSelectionPenaltyProperties(
                    Duration.ofDays(1),
                    Duration.ofDays(7),
                    Duration.ofDays(30),
                    new BigDecimal("10.0"),
                    new BigDecimal("5.0"),
                    new BigDecimal("2.0")
            );
        }

        @Bean
        FoodSearchPreferencePolicyProperties policyProperties() {
            return new FoodSearchPreferencePolicyProperties(POLICY_VERSION);
        }

        @Bean
        FoodSearchPreferenceCacheProperties cacheProperties() {
            return new FoodSearchPreferenceCacheProperties(Duration.ofMinutes(30));
        }

        @Bean
        FoodSearchPreferenceCacheMetrics preferenceCacheMetrics() {
            return new FoodSearchPreferenceCacheMetrics(new SimpleMeterRegistry());
        }

        @Bean
        InMemoryPreferenceCache preferenceCache() {
            return new InMemoryPreferenceCache();
        }
    }

    static class InMemoryPreferenceCache implements FoodSearchPreferenceCache {

        private final Map<CacheKey, List<FoodSearchPreference>> values = new HashMap<>();
        private int findCount;
        private int putCount;

        @Override
        public Optional<List<FoodSearchPreference>> find(
                UUID memberId,
                String policyVersion
        ) {
            findCount++;
            return Optional.ofNullable(values.get(new CacheKey(memberId, policyVersion)));
        }

        @Override
        public void put(
                UUID memberId,
                String policyVersion,
                List<FoodSearchPreference> preferences,
                Duration ttl
        ) {
            putCount++;
            values.put(new CacheKey(memberId, policyVersion), List.copyOf(preferences));
        }

        int findCount() {
            return findCount;
        }

        int putCount() {
            return putCount;
        }

        void clear() {
            values.clear();
            findCount = 0;
            putCount = 0;
        }

        private record CacheKey(UUID memberId, String policyVersion) {
        }
    }
}
