package com.recommendfood.backend.searchhistory.internal.application;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.recommendfood.backend.searchhistory.FoodSearchPreferenceCandidate;
import com.recommendfood.backend.searchhistory.FoodSearchPreferenceScoreProvider;

/**
 * 회원의 집계된 검색 선호도를 한 번 조회해 음식 후보 목록의 점수를 계산한다.
 */
@Service
public class FoodSearchPreferenceCandidateScoringService
        implements FoodSearchPreferenceScoreProvider {

    private final FoodSearchPreferenceQueryService preferenceQueryService;
    private final FoodSearchPreferenceCandidateScoreCalculator scoreCalculator;
    private final FoodRecentSelectionPenaltyCalculator penaltyCalculator;
    private final FoodRecentSelectionQueryService recentSelectionQueryService;
    private final FoodSearchPreferencePolicyProperties policyProperties;

    /**
     * 검색 선호도 기반 후보 점수 서비스를 생성한다.
     *
     * @param preferenceQueryService Redis 우선 검색 선호도 조회 서비스
     * @param scoreCalculator 음식 후보 점수 계산기
     * @param penaltyCalculator 최근 선택 음식 감점 계산기
     * @param recentSelectionQueryService 후보별 마지막 선택 시각 조회 서비스
     * @param policyProperties 조회할 점수 정책 버전 설정
     */
    public FoodSearchPreferenceCandidateScoringService(
            FoodSearchPreferenceQueryService preferenceQueryService,
            FoodSearchPreferenceCandidateScoreCalculator scoreCalculator,
            FoodRecentSelectionPenaltyCalculator penaltyCalculator,
            FoodRecentSelectionQueryService recentSelectionQueryService,
            FoodSearchPreferencePolicyProperties policyProperties
    ) {
        this.preferenceQueryService = preferenceQueryService;
        this.scoreCalculator = scoreCalculator;
        this.penaltyCalculator = penaltyCalculator;
        this.recentSelectionQueryService = recentSelectionQueryService;
        this.policyProperties = policyProperties;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Map<Long, BigDecimal> calculateScores(
            UUID memberId,
            List<FoodSearchPreferenceCandidate> candidates
    ) {
        if (candidates.isEmpty()) {
            return Map.of();
        }
        List<FoodSearchPreference> preferences =
                preferenceQueryService.findPreferences(memberId, policyProperties.version());
        Map<Long, Instant> latestSelections =
                recentSelectionQueryService.findLatestSelections(
                        memberId,
                        candidates.stream()
                                .map(FoodSearchPreferenceCandidate::foodId)
                                .collect(Collectors.toUnmodifiableSet())
                );
        Map<Long, BigDecimal> preferenceScores = scoreCalculator.calculateScores(candidates, preferences);
        Map<Long, BigDecimal> scores = new LinkedHashMap<>();
        for (FoodSearchPreferenceCandidate candidate : candidates) {
            BigDecimal preferenceScore = preferenceScores.get(candidate.foodId());
            BigDecimal recentSelectionPenalty =
                    penaltyCalculator.calculate(latestSelections.get(candidate.foodId()));
            scores.put(candidate.foodId(), preferenceScore.subtract(recentSelectionPenalty));
        }
        return Map.copyOf(scores);
    }
}
