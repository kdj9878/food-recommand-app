package com.recommendfood.backend.searchhistory.internal.application;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.ApplicationArguments;

import com.recommendfood.backend.searchhistory.internal.repository.FoodSearchPreferenceAggregateRepository;

@ExtendWith(MockitoExtension.class)
class FoodSearchPreferencePolicyTransitionValidatorTest {

    private static final Instant NOW = Instant.parse("2026-07-28T12:00:00Z");
    private static final String POLICY_VERSION = "v2";

    @Mock
    FoodSearchPreferenceAggregateRepository repository;

    @Mock
    ApplicationArguments arguments;

    @Mock
    FoodSearchPreferencePolicyTransitionMetrics metrics;

    @DisplayName("전환 검증이 비활성화되면 집계 저장소를 조회하지 않는다")
    @Test
    void skipsValidationWhenDisabled() {
        var validator = validator(false, 100, Duration.ofDays(2));

        assertThatCode(() -> validator.run(arguments)).doesNotThrowAnyException();

        verify(repository, never()).countMembersByPolicyVersion(POLICY_VERSION);
        verify(metrics).recordSkipped();
    }

    @DisplayName("새 정책으로 집계된 회원 수가 최소 기준보다 적으면 시작을 거부한다")
    @Test
    void rejectsInsufficientMemberCount() {
        given(repository.countMembersByPolicyVersion(POLICY_VERSION)).willReturn(99L);
        var validator = validator(true, 100, Duration.ofDays(2));

        assertThatThrownBy(() -> validator.run(arguments))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("집계 회원 수가 최소 기준보다 적습니다")
                .hasMessageContaining("policyVersion=v2")
                .hasMessageContaining("memberCount=99");

        verify(repository, never()).findLatestCalculatedAtByPolicyVersion(POLICY_VERSION);
        verify(metrics).recordInsufficientMembers(99);
    }

    @DisplayName("집계 회원 수는 충족하지만 최신 계산 시각이 없으면 시작을 거부한다")
    @Test
    void rejectsMissingLatestCalculationTime() {
        given(repository.countMembersByPolicyVersion(POLICY_VERSION)).willReturn(100L);
        given(repository.findLatestCalculatedAtByPolicyVersion(POLICY_VERSION))
                .willReturn(Optional.empty());
        var validator = validator(true, 100, Duration.ofDays(2));

        assertThatThrownBy(() -> validator.run(arguments))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("최신 집계 시각이 없습니다")
                .hasMessageContaining("policyVersion=v2");
        verify(metrics).recordMissingLatestAggregate(100);
    }

    @DisplayName("새 정책의 최신 집계 결과가 허용 기간보다 오래되면 시작을 거부한다")
    @Test
    void rejectsStaleAggregation() {
        given(repository.countMembersByPolicyVersion(POLICY_VERSION)).willReturn(100L);
        given(repository.findLatestCalculatedAtByPolicyVersion(POLICY_VERSION))
                .willReturn(Optional.of(NOW.minus(Duration.ofDays(2)).minusSeconds(1)));
        var validator = validator(true, 100, Duration.ofDays(2));

        assertThatThrownBy(() -> validator.run(arguments))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("허용 기간보다 오래되었습니다")
                .hasMessageContaining("policyVersion=v2");
        verify(metrics).recordStale(
                100,
                NOW.minus(Duration.ofDays(2)).minusSeconds(1),
                NOW
        );
    }

    @DisplayName("회원 수와 최신성 기준을 모두 만족하면 정책 버전 전환을 허용한다")
    @Test
    void acceptsReadyPolicyVersion() {
        given(repository.countMembersByPolicyVersion(POLICY_VERSION)).willReturn(100L);
        given(repository.findLatestCalculatedAtByPolicyVersion(POLICY_VERSION))
                .willReturn(Optional.of(NOW.minus(Duration.ofDays(2))));
        var validator = validator(true, 100, Duration.ofDays(2));

        assertThatCode(() -> validator.run(arguments)).doesNotThrowAnyException();
        verify(metrics).recordSuccess(100, NOW.minus(Duration.ofDays(2)), NOW);
    }

    private FoodSearchPreferencePolicyTransitionValidator validator(
            boolean enabled,
            long minimumMemberCount,
            Duration maximumAggregateAge
    ) {
        return new FoodSearchPreferencePolicyTransitionValidator(
                repository,
                new FoodSearchPreferencePolicyProperties(POLICY_VERSION),
                new FoodSearchPreferencePolicyTransitionProperties(
                        enabled,
                        minimumMemberCount,
                        maximumAggregateAge
                ),
                metrics,
                Clock.fixed(NOW, ZoneOffset.UTC)
        );
    }
}
