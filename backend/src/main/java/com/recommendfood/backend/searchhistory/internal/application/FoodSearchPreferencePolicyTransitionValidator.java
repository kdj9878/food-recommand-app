package com.recommendfood.backend.searchhistory.internal.application;

import java.time.Clock;
import java.time.Instant;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import com.recommendfood.backend.searchhistory.internal.repository.FoodSearchPreferenceAggregateRepository;

import lombok.extern.slf4j.Slf4j;

/**
 * API가 새 검색 점수 정책 버전을 사용하기 전에 집계 데이터의 준비 상태를 검증한다.
 *
 * <p>전환 검증이 활성화된 배포에서만 실행하며, 최소 집계 회원 수 또는 최신성 기준을
 * 만족하지 못하면 애플리케이션 시작을 중단한다. 회원 식별자나 선호 조건은 로그에
 * 기록하지 않는다.</p>
 */
@Slf4j
@Component
public class FoodSearchPreferencePolicyTransitionValidator implements ApplicationRunner {

    private final FoodSearchPreferenceAggregateRepository repository;
    private final FoodSearchPreferencePolicyProperties policyProperties;
    private final FoodSearchPreferencePolicyTransitionProperties transitionProperties;
    private final FoodSearchPreferencePolicyTransitionMetrics metrics;
    private final Clock clock;

    /**
     * 정책 전환 검증기를 생성한다.
     *
     * @param repository 검색 선호도 집계 읽기 저장소
     * @param policyProperties API가 사용할 점수 정책 설정
     * @param transitionProperties 전환 검증 기준
     * @param metrics 전환 검증 운영 지표
     * @param clock 최신 집계 시각 검증 기준 시계
     */
    public FoodSearchPreferencePolicyTransitionValidator(
            FoodSearchPreferenceAggregateRepository repository,
            FoodSearchPreferencePolicyProperties policyProperties,
            FoodSearchPreferencePolicyTransitionProperties transitionProperties,
            FoodSearchPreferencePolicyTransitionMetrics metrics,
            Clock clock
    ) {
        this.repository = repository;
        this.policyProperties = policyProperties;
        this.transitionProperties = transitionProperties;
        this.metrics = metrics;
        this.clock = clock;
    }

    /**
     * 활성화된 경우 설정된 정책 버전의 집계 건수와 최신 계산 시각을 검증한다.
     *
     * @param args 애플리케이션 시작 인자
     * @throws IllegalStateException 새 정책 버전의 집계가 전환 기준을 만족하지 못한 경우
     */
    @Override
    public void run(ApplicationArguments args) {
        if (!transitionProperties.enabled()) {
            metrics.recordSkipped();
            return;
        }

        String policyVersion = policyProperties.version();
        long memberCount = repository.countMembersByPolicyVersion(policyVersion);
        if (memberCount < transitionProperties.minimumMemberCount()) {
            metrics.recordInsufficientMembers(memberCount);
            throw new IllegalStateException(
                    "검색 점수 정책 버전 전환 검증에 실패했습니다. "
                            + "정책 버전의 집계 회원 수가 최소 기준보다 적습니다. "
                            + "policyVersion=" + policyVersion
                            + ", memberCount=" + memberCount
                            + ", minimumMemberCount="
                            + transitionProperties.minimumMemberCount()
            );
        }

        Instant latestCalculatedAt = repository
                .findLatestCalculatedAtByPolicyVersion(policyVersion)
                .orElse(null);
        if (latestCalculatedAt == null) {
            metrics.recordMissingLatestAggregate(memberCount);
            throw new IllegalStateException(
                    "검색 점수 정책 버전 전환 검증에 실패했습니다. "
                            + "정책 버전의 최신 집계 시각이 없습니다. "
                            + "policyVersion=" + policyVersion
            );
        }
        Instant now = clock.instant();
        Instant oldestAllowed = now
                .minus(transitionProperties.maximumAggregateAge());
        if (latestCalculatedAt.isBefore(oldestAllowed)) {
            metrics.recordStale(memberCount, latestCalculatedAt, now);
            throw new IllegalStateException(
                    "검색 점수 정책 버전 전환 검증에 실패했습니다. "
                            + "정책 버전의 최신 집계 결과가 허용 기간보다 오래되었습니다. "
                            + "policyVersion=" + policyVersion
                            + ", latestCalculatedAt=" + latestCalculatedAt
                            + ", maximumAggregateAge="
                            + transitionProperties.maximumAggregateAge()
            );
        }

        metrics.recordSuccess(memberCount, latestCalculatedAt, now);
        log.info(
                "검색 점수 정책 버전 전환 검증을 통과했습니다. "
                        + "policyVersion={}, memberCount={}, latestCalculatedAt={}",
                policyVersion,
                memberCount,
                latestCalculatedAt
        );
    }
}
