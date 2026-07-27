package com.recommendfood.backend.searchhistory.internal.application;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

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
    private final FoodSearchPreferencePolicyProperties policyProperties;

    /**
     * 검색 선호도 기반 후보 점수 서비스를 생성한다.
     *
     * @param preferenceQueryService Redis 우선 검색 선호도 조회 서비스
     * @param scoreCalculator 음식 후보 점수 계산기
     * @param penaltyCalculator 최근 선택 음식 감점 계산기
     * @param policyProperties 조회할 점수 정책 버전 설정
     */
    public FoodSearchPreferenceCandidateScoringService(
            FoodSearchPreferenceQueryService preferenceQueryService,
            FoodSearchPreferenceCandidateScoreCalculator scoreCalculator,
            FoodRecentSelectionPenaltyCalculator penaltyCalculator,
            FoodSearchPreferencePolicyProperties policyProperties
    ) {
        this.preferenceQueryService = preferenceQueryService;
        this.scoreCalculator = scoreCalculator;
        this.penaltyCalculator = penaltyCalculator;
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
        Map<Long, BigDecimal> scores = new LinkedHashMap<>();
        for (FoodSearchPreferenceCandidate candidate : candidates) {
            BigDecimal preferenceScore = scoreCalculator.calculate(candidate, preferences);
            BigDecimal recentSelectionPenalty =
                    penaltyCalculator.calculate(candidate.lastSelectedAt());
            scores.put(candidate.foodId(), preferenceScore.subtract(recentSelectionPenalty));
        }
        return Map.copyOf(scores);
    }
}
