package com.recommendfood.backend.searchhistory.internal.application;

import static com.recommendfood.common.domain.searchhistory.FoodSearchPreferenceType.CATEGORY;
import static com.recommendfood.common.domain.searchhistory.FoodSearchPreferenceType.CUISINE_TYPE;
import static com.recommendfood.common.domain.searchhistory.FoodSearchPreferenceType.FOOD;
import static com.recommendfood.common.domain.searchhistory.FoodSearchPreferenceType.TAG;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.recommendfood.backend.searchhistory.FoodSearchPreferenceCandidate;
import com.recommendfood.common.domain.searchhistory.FoodSearchPreferenceType;

/**
 * 회원의 조건별 검색 선호도를 음식 후보 속성에 맞춰 점수로 변환한다.
 */
@Component
public class FoodSearchPreferenceCandidateScoreCalculator {

    /**
     * 후보 속성과 일치하는 선호도가 없을 때 사용하는 기본 점수이다.
     */
    private static final BigDecimal ZERO = BigDecimal.ZERO;

    private final FoodSearchPreferenceCandidateScoringProperties properties;

    /**
     * 검색 선호도 후보 점수 계산기를 생성한다.
     *
     * @param properties 조건 종류별 결합 가중치
     */
    public FoodSearchPreferenceCandidateScoreCalculator(
            FoodSearchPreferenceCandidateScoringProperties properties
    ) {
        this.properties = properties;
    }

    /**
     * 선호도를 한 번 인덱싱해 음식 후보별 가중 합을 계산한다.
     *
     * <p>음식은 ID 문자열, 요리 유형과 카테고리는 코드로 비교한다. 태그는 후보와 일치하는
     * 모든 선호 점수를 합산한 뒤 태그 가중치를 한 번 적용한다.</p>
     *
     * @param candidates 점수를 계산할 음식 후보 목록
     * @param preferences 회원의 조건별 검색 선호도
     * @return 음식 ID별 불변 점수 맵. 후보가 없으면 빈 맵, 중복 ID는 마지막 후보 점수 유지
     */
    public Map<Long, BigDecimal> calculateScores(
            List<FoodSearchPreferenceCandidate> candidates,
            List<FoodSearchPreference> preferences
    ) {
        if (candidates.isEmpty()) {
            return Map.of();
        }
        Map<PreferenceKey, BigDecimal> scores = index(preferences);
        Map<Long, BigDecimal> results = new HashMap<>();
        for (FoodSearchPreferenceCandidate candidate : candidates) {
            results.put(candidate.foodId(), calculate(candidate, scores));
        }
        return Map.copyOf(results);
    }

    private BigDecimal calculate(
            FoodSearchPreferenceCandidate candidate,
            Map<PreferenceKey, BigDecimal> scores
    ) {
        BigDecimal foodScore = score(scores, FOOD, Long.toString(candidate.foodId()));
        BigDecimal cuisineTypeScore =
                score(scores, CUISINE_TYPE, candidate.cuisineTypeCode());
        BigDecimal categoryScore = score(scores, CATEGORY, candidate.categoryCode());
        BigDecimal tagScore = candidate.tagCodes().stream()
                .map(tagCode -> score(scores, TAG, tagCode))
                .reduce(ZERO, BigDecimal::add);

        return foodScore.multiply(properties.foodWeight())
                .add(cuisineTypeScore.multiply(properties.cuisineTypeWeight()))
                .add(categoryScore.multiply(properties.categoryWeight()))
                .add(tagScore.multiply(properties.tagWeight()));
    }

    /**
     * 선호도 목록을 조건 종류와 조건 키로 바로 조회할 수 있는 점수 맵으로 변환한다.
     *
     * <p>동일 조건이 여러 번 전달되면 각 점수를 합산한다.</p>
     *
     * @param preferences 인덱싱할 조건별 검색 선호도
     * @return 조건 종류와 키를 조합한 선호 점수 맵
     */
    private Map<PreferenceKey, BigDecimal> index(List<FoodSearchPreference> preferences) {
        Map<PreferenceKey, BigDecimal> scores = new HashMap<>();
        for (FoodSearchPreference preference : preferences) {
            PreferenceKey key = new PreferenceKey(
                    preference.preferenceType(),
                    preference.preferenceKey()
            );
            scores.merge(key, preference.score(), BigDecimal::add);
        }
        return scores;
    }

    /**
     * 조건 종류와 키에 해당하는 선호 점수를 반환한다.
     *
     * @param scores 조건별 선호 점수 맵
     * @param type 조회할 선호 조건 종류
     * @param key 조회할 음식 ID 문자열 또는 조건 코드
     * @return 일치하는 선호 점수, 일치하는 값이 없으면 {@code 0}
     */
    private BigDecimal score(
            Map<PreferenceKey, BigDecimal> scores,
            FoodSearchPreferenceType type,
            String key
    ) {
        return scores.getOrDefault(new PreferenceKey(type, key), ZERO);
    }

    /**
     * 선호 조건 종류와 키를 함께 사용하는 점수 조회 키이다.
     *
     * @param type 선호 조건 종류
     * @param key 음식 ID 문자열 또는 조건 코드
     */
    private record PreferenceKey(FoodSearchPreferenceType type, String key) {
    }
}
