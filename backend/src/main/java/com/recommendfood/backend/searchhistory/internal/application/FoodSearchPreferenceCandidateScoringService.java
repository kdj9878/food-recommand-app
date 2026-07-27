package com.recommendfood.backend.searchhistory.internal.application;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;

/**
 * 회원의 집계된 검색 선호도를 이용해 음식 후보 점수를 계산한다.
 */
@Service
public class FoodSearchPreferenceCandidateScoringService {

    private final FoodSearchPreferenceQueryService preferenceQueryService;
    private final FoodSearchPreferenceCandidateScoreCalculator scoreCalculator;
    private final FoodRecentSelectionPenaltyCalculator penaltyCalculator;

    /**
     * 검색 선호도 기반 후보 점수 서비스를 생성한다.
     *
     * @param preferenceQueryService Redis 우선 검색 선호도 조회 서비스
     * @param scoreCalculator 음식 후보 점수 계산기
     * @param penaltyCalculator 최근 선택 음식 감점 계산기
     */
    public FoodSearchPreferenceCandidateScoringService(
            FoodSearchPreferenceQueryService preferenceQueryService,
            FoodSearchPreferenceCandidateScoreCalculator scoreCalculator,
            FoodRecentSelectionPenaltyCalculator penaltyCalculator
    ) {
        this.preferenceQueryService = preferenceQueryService;
        this.scoreCalculator = scoreCalculator;
        this.penaltyCalculator = penaltyCalculator;
    }

    /**
     * 한 음식 후보의 검색 선호도 기반 점수를 계산한다.
     *
     * @param memberId 회원 식별자
     * @param policyVersion 점수 정책 버전
     * @param candidate 점수를 계산할 음식 후보
     * @return 검색 선호도 점수에서 최근 선택 감점을 차감한 최종 후보 점수
     */
    public BigDecimal calculate(
            UUID memberId,
            String policyVersion,
            FoodSearchPreferenceCandidate candidate
    ) {
        List<FoodSearchPreference> preferences =
                preferenceQueryService.findPreferences(memberId, policyVersion);
        BigDecimal preferenceScore = scoreCalculator.calculate(candidate, preferences);
        BigDecimal recentSelectionPenalty =
                penaltyCalculator.calculate(candidate.lastSelectedAt());
        return preferenceScore.subtract(recentSelectionPenalty);
    }
}
