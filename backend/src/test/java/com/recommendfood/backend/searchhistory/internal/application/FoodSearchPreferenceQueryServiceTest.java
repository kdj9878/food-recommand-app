package com.recommendfood.backend.searchhistory.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.recommendfood.backend.searchhistory.internal.repository.FoodSearchPreferenceAggregateRepository;
import com.recommendfood.common.domain.searchhistory.FoodSearchPreferenceAggregate;
import com.recommendfood.common.domain.searchhistory.FoodSearchPreferenceType;

@ExtendWith(MockitoExtension.class)
class FoodSearchPreferenceQueryServiceTest {

    private static final UUID MEMBER_ID =
            UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final String POLICY_VERSION = "v1";
    private static final Duration TTL = Duration.ofMinutes(30);
    private static final Instant CALCULATED_AT = Instant.parse("2026-07-25T12:00:00Z");

    @Mock
    FoodSearchPreferenceCache cache;

    @Mock
    FoodSearchPreferenceAggregateRepository repository;

    @Mock
    FoodSearchPreferenceCacheMetrics metrics;

    FoodSearchPreferenceQueryService service;

    @BeforeEach
    void setUp() {
        service = new FoodSearchPreferenceQueryService(
                cache,
                repository,
                new FoodSearchPreferenceCacheProperties(TTL),
                metrics
        );
    }

    @DisplayName("Redis에 검색 선호도가 있으면 DB에 접근하지 않는다")
    @Test
    void returnsCachedPreferencesWithoutDatabaseAccess() {
        List<FoodSearchPreference> cached = List.of(preference());
        given(cache.find(MEMBER_ID, POLICY_VERSION)).willReturn(Optional.of(cached));

        assertThat(service.findPreferences(MEMBER_ID, POLICY_VERSION)).isEqualTo(cached);

        verify(repository, never()).findAllByMemberIdAndPolicyVersion(MEMBER_ID, POLICY_VERSION);
        verify(cache, never()).put(MEMBER_ID, POLICY_VERSION, cached, TTL);
        verify(metrics).recordHit();
    }

    @DisplayName("캐시 miss 시 DB 집계 결과를 조회하고 Redis에 저장한다")
    @Test
    void loadsFromDatabaseAndCachesOnMiss() {
        given(cache.find(MEMBER_ID, POLICY_VERSION)).willReturn(Optional.empty());
        given(repository.findAllByMemberIdAndPolicyVersion(MEMBER_ID, POLICY_VERSION))
                .willReturn(List.of(aggregate()));

        List<FoodSearchPreference> result =
                service.findPreferences(MEMBER_ID, POLICY_VERSION);

        assertThat(result).containsExactly(preference());
        verify(cache).put(MEMBER_ID, POLICY_VERSION, result, TTL);
        verify(metrics).recordMiss();
    }

    @DisplayName("집계 결과가 없어도 빈 목록을 Redis에 저장한다")
    @Test
    void cachesEmptyDatabaseResult() {
        given(cache.find(MEMBER_ID, POLICY_VERSION)).willReturn(Optional.empty());
        given(repository.findAllByMemberIdAndPolicyVersion(MEMBER_ID, POLICY_VERSION))
                .willReturn(List.of());

        List<FoodSearchPreference> result =
                service.findPreferences(MEMBER_ID, POLICY_VERSION);

        assertThat(result).isEmpty();
        verify(cache).put(MEMBER_ID, POLICY_VERSION, List.of(), TTL);
    }

    @DisplayName("Redis 조회 장애 시 DB 집계 결과로 대체한다")
    @Test
    void fallsBackToDatabaseWhenCacheReadFails() {
        given(cache.find(MEMBER_ID, POLICY_VERSION))
                .willThrow(new IllegalStateException("redis unavailable"));
        given(repository.findAllByMemberIdAndPolicyVersion(MEMBER_ID, POLICY_VERSION))
                .willReturn(List.of(aggregate()));

        assertThat(service.findPreferences(MEMBER_ID, POLICY_VERSION))
                .containsExactly(preference());
        verify(metrics).recordReadFailure();
        verify(metrics, never()).recordMiss();
    }

    @DisplayName("Redis 저장 장애가 발생해도 DB 조회 결과를 반환한다")
    @Test
    void returnsDatabaseResultWhenCacheWriteFails() {
        FoodSearchPreference preference = preference();
        given(cache.find(MEMBER_ID, POLICY_VERSION)).willReturn(Optional.empty());
        given(repository.findAllByMemberIdAndPolicyVersion(MEMBER_ID, POLICY_VERSION))
                .willReturn(List.of(aggregate()));
        willThrow(new IllegalStateException("redis unavailable"))
                .given(cache)
                .put(MEMBER_ID, POLICY_VERSION, List.of(preference), TTL);

        assertThat(service.findPreferences(MEMBER_ID, POLICY_VERSION))
                .containsExactly(preference);
        verify(metrics).recordMiss();
        verify(metrics).recordWriteFailure();
    }

    @DisplayName("Redis 읽기와 쓰기가 모두 실패해도 DB 집계 결과를 반환한다")
    @Test
    void returnsDatabaseResultWhenRedisIsUnavailable() {
        given(cache.find(MEMBER_ID, POLICY_VERSION))
                .willThrow(new IllegalStateException("redis read unavailable"));
        given(repository.findAllByMemberIdAndPolicyVersion(
                MEMBER_ID,
                POLICY_VERSION
        )).willReturn(List.of(aggregate()));
        willThrow(new IllegalStateException("redis write unavailable"))
                .given(cache)
                .put(
                        MEMBER_ID,
                        POLICY_VERSION,
                        List.of(preference()),
                        TTL
                );

        assertThat(service.findPreferences(MEMBER_ID, POLICY_VERSION))
                .containsExactly(preference());
        verify(repository).findAllByMemberIdAndPolicyVersion(
                MEMBER_ID,
                POLICY_VERSION
        );
        verify(metrics).recordReadFailure();
        verify(metrics).recordWriteFailure();
    }

    @DisplayName("정책 버전을 전환하거나 되돌려도 버전별 캐시와 DB 결과를 분리한다")
    @Test
    void isolatesPreferencesAcrossPolicyTransitionAndRollback() {
        String nextPolicyVersion = "v2";
        List<FoodSearchPreference> current = List.of(preference());
        FoodSearchPreferenceAggregate nextAggregate =
                FoodSearchPreferenceAggregate.create(
                        MEMBER_ID,
                        FoodSearchPreferenceType.CUISINE_TYPE,
                        "KR",
                        new BigDecimal("7.00000000"),
                        nextPolicyVersion,
                        CALCULATED_AT
                );
        given(cache.find(MEMBER_ID, POLICY_VERSION))
                .willReturn(Optional.of(current));
        given(cache.find(MEMBER_ID, nextPolicyVersion))
                .willReturn(Optional.empty());
        given(repository.findAllByMemberIdAndPolicyVersion(
                MEMBER_ID,
                nextPolicyVersion
        )).willReturn(List.of(nextAggregate));

        assertThat(service.findPreferences(MEMBER_ID, POLICY_VERSION))
                .isEqualTo(current);
        assertThat(service.findPreferences(MEMBER_ID, nextPolicyVersion))
                .singleElement()
                .satisfies(preference -> {
                    assertThat(preference.preferenceKey()).isEqualTo("KR");
                    assertThat(preference.score()).isEqualByComparingTo("7.0");
                });
        assertThat(service.findPreferences(MEMBER_ID, POLICY_VERSION))
                .isEqualTo(current);

        verify(cache).put(
                MEMBER_ID,
                nextPolicyVersion,
                List.of(new FoodSearchPreference(
                        FoodSearchPreferenceType.CUISINE_TYPE,
                        "KR",
                        new BigDecimal("7.00000000"),
                        CALCULATED_AT
                )),
                TTL
        );
        verify(repository, never()).findAllByMemberIdAndPolicyVersion(
                MEMBER_ID,
                POLICY_VERSION
        );
    }

    private FoodSearchPreferenceAggregate aggregate() {
        return FoodSearchPreferenceAggregate.create(
                MEMBER_ID,
                FoodSearchPreferenceType.CUISINE_TYPE,
                "JP",
                new BigDecimal("4.50000000"),
                POLICY_VERSION,
                CALCULATED_AT
        );
    }

    private FoodSearchPreference preference() {
        return new FoodSearchPreference(
                FoodSearchPreferenceType.CUISINE_TYPE,
                "JP",
                new BigDecimal("4.50000000"),
                CALCULATED_AT
        );
    }
}
