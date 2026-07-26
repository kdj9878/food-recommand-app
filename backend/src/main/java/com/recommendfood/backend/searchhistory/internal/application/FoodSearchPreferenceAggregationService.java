package com.recommendfood.backend.searchhistory.internal.application;

import static java.util.Objects.requireNonNull;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.recommendfood.backend.food.FoodCatalog;
import com.recommendfood.backend.searchhistory.internal.domain.FoodSearchPreferenceAggregate;
import com.recommendfood.backend.searchhistory.internal.domain.FoodSearchPreferenceType;
import com.recommendfood.backend.searchhistory.internal.domain.FoodSearchSession;
import com.recommendfood.backend.searchhistory.internal.repository.FoodSearchPreferenceAggregateRepository;
import com.recommendfood.backend.searchhistory.internal.repository.FoodSearchSessionRepository;

/**
 * 회원의 검색 세션을 조건별 최근성 점수로 집계하고 정책 버전별 결과를 저장한다.
 *
 * <p>동일 회원과 정책 버전의 기존 결과를 한 트랜잭션에서 삭제한 뒤 새 결과로 교체한다.
 * 따라서 같은 검색 이력과 계산 기준 시각으로 재실행해도 집계 행이 중복되지 않는다.</p>
 */
@Service
public class FoodSearchPreferenceAggregationService {

    /**
     * DB 집계 점수 컬럼에 저장할 소수점 이하 자릿수.
     */
    private static final int STORED_SCORE_SCALE = 8;

    private final FoodSearchSessionRepository sessionRepository;
    private final FoodSearchPreferenceAggregateRepository aggregateRepository;
    private final FoodCatalog foodCatalog;
    private final FoodSearchRecencyScoreCalculator scoreCalculator;
    private final FoodSearchScoringProperties properties;
    private final Clock clock;

    /**
     * 회원별 검색 선호도 집계 서비스를 생성한다.
     *
     * @param sessionRepository 원본 검색 세션 저장소
     * @param aggregateRepository 조건별 선호도 집계 저장소
     * @param foodCatalog 검색어와 정확히 일치하는 음식 ID를 조회할 카탈로그
     * @param scoreCalculator 검색 한 건의 최근성 기여 점수 계산기
     * @param properties 점수 조회 기간과 정책 버전 설정
     * @param clock 점수 계산 기준 시각에 사용할 시계
     */
    public FoodSearchPreferenceAggregationService(
            FoodSearchSessionRepository sessionRepository,
            FoodSearchPreferenceAggregateRepository aggregateRepository,
            FoodCatalog foodCatalog,
            FoodSearchRecencyScoreCalculator scoreCalculator,
            FoodSearchScoringProperties properties,
            Clock clock
    ) {
        this.sessionRepository = sessionRepository;
        this.aggregateRepository = aggregateRepository;
        this.foodCatalog = foodCatalog;
        this.scoreCalculator = scoreCalculator;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * 한 회원의 검색 이력을 현재 정책 버전의 조건별 선호 점수로 다시 집계한다.
     *
     * <p>음식명 점수는 정규화된 검색어가 실제 음식명과 정확히 일치할 때만 생성한다.
     * 요리 유형, 카테고리 및 태그는 검색 세션에 저장된 정규화 코드를 개별 조건으로
     * 합산한다.</p>
     *
     * @param memberId 집계 대상 회원 식별자
     * @return 처리한 세션 수와 저장한 집계 수
     * @throws NullPointerException 회원 식별자가 없는 경우
     */
    @Transactional
    public FoodSearchPreferenceAggregationResult aggregate(UUID memberId) {
        UUID requiredMemberId = requireNonNull(memberId, "회원 ID가 필요합니다.");
        Instant calculatedAt = Instant.now(clock);
        Instant searchedAt = calculatedAt.minus(properties.lookbackPeriod());
        List<FoodSearchSession> sessions =
                sessionRepository.findAggregationTargets(requiredMemberId, searchedAt);
        Map<String, Long> foodIdsByName = findFoodIdsByName(sessions);
        Map<PreferenceKey, BigDecimal> scores = calculateScores(
                sessions,
                foodIdsByName,
                calculatedAt
        );

        List<FoodSearchPreferenceAggregate> aggregates = toAggregates(
                requiredMemberId,
                scores,
                calculatedAt
        );
        aggregateRepository.deleteAggregationResults(
                requiredMemberId,
                properties.policyVersion()
        );
        aggregateRepository.saveAll(aggregates);

        return new FoodSearchPreferenceAggregationResult(
                sessions.size(),
                aggregates.size(),
                calculatedAt,
                properties.policyVersion()
        );
    }

    /**
     * 검색 세션의 고유 검색어를 음식 카탈로그에서 한 번에 조회한다.
     *
     * @param sessions 집계 대상 검색 세션
     * @return 정확히 일치하는 정규화 음식명별 음식 ID
     */
    private Map<String, Long> findFoodIdsByName(List<FoodSearchSession> sessions) {
        Set<String> normalizedQueries = sessions.stream()
                .map(FoodSearchSession::getNormalizedQuery)
                .filter(query -> !query.isEmpty())
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (normalizedQueries.isEmpty()) {
            return Map.of();
        }
        return foodCatalog.findFoodIdsByExactNames(normalizedQueries);
    }

    /**
     * 모든 검색 세션의 조건별 최근성 기여 점수를 합산한다.
     *
     * @param sessions 집계 대상 검색 세션
     * @param foodIdsByName 정확히 일치하는 음식명별 음식 ID
     * @param calculatedAt 점수 계산 기준 시각
     * @return 조건 종류와 키별 합산 점수
     */
    private Map<PreferenceKey, BigDecimal> calculateScores(
            List<FoodSearchSession> sessions,
            Map<String, Long> foodIdsByName,
            Instant calculatedAt
    ) {
        Map<PreferenceKey, BigDecimal> scores = new LinkedHashMap<>();
        for (FoodSearchSession session : sessions) {
            Long foodId = foodIdsByName.get(session.getNormalizedQuery());
            if (foodId != null) {
                addScore(
                        scores,
                        FoodSearchPreferenceType.FOOD,
                        foodId.toString(),
                        session.getSearchedAt(),
                        calculatedAt
                );
            }
            addScores(
                    scores,
                    FoodSearchPreferenceType.CUISINE_TYPE,
                    codes(session.getCuisineTypeCodes()),
                    session.getSearchedAt(),
                    calculatedAt
            );
            addScores(
                    scores,
                    FoodSearchPreferenceType.CATEGORY,
                    codes(session.getCategoryCodes()),
                    session.getSearchedAt(),
                    calculatedAt
            );
            addScores(
                    scores,
                    FoodSearchPreferenceType.TAG,
                    codes(session.getTagCodes()),
                    session.getSearchedAt(),
                    calculatedAt
            );
        }
        return scores;
    }

    /**
     * 같은 종류의 여러 검색 조건에 한 검색 세션의 기여 점수를 각각 더한다.
     *
     * @param scores 누적 중인 조건별 점수
     * @param preferenceType 검색 조건 종류
     * @param preferenceKeys 검색 조건 키
     * @param searchedAt 검색 시각
     * @param calculatedAt 점수 계산 기준 시각
     */
    private void addScores(
            Map<PreferenceKey, BigDecimal> scores,
            FoodSearchPreferenceType preferenceType,
            Collection<String> preferenceKeys,
            Instant searchedAt,
            Instant calculatedAt
    ) {
        if (preferenceKeys.isEmpty()) {
            return;
        }
        BigDecimal contribution = scoreCalculator.calculateContribution(
                preferenceType,
                searchedAt,
                calculatedAt
        );
        preferenceKeys.forEach(key -> scores.merge(
                new PreferenceKey(preferenceType, key),
                contribution,
                BigDecimal::add
        ));
    }

    /**
     * 단일 검색 조건에 검색 세션의 최근성 기여 점수를 더한다.
     *
     * @param scores 누적 중인 조건별 점수
     * @param preferenceType 검색 조건 종류
     * @param preferenceKey 검색 조건 키
     * @param searchedAt 검색 시각
     * @param calculatedAt 점수 계산 기준 시각
     */
    private void addScore(
            Map<PreferenceKey, BigDecimal> scores,
            FoodSearchPreferenceType preferenceType,
            String preferenceKey,
            Instant searchedAt,
            Instant calculatedAt
    ) {
        BigDecimal contribution = scoreCalculator.calculateContribution(
                preferenceType,
                searchedAt,
                calculatedAt
        );
        scores.merge(
                new PreferenceKey(preferenceType, preferenceKey),
                contribution,
                BigDecimal::add
        );
    }

    /**
     * 쉼표로 직렬화된 검색 조건 코드를 개별 코드로 복원한다.
     *
     * @param serializedCodes 검색 세션에 저장된 코드 문자열
     * @return 개별 검색 조건 코드
     */
    private List<String> codes(String serializedCodes) {
        if (serializedCodes.isEmpty()) {
            return List.of();
        }
        return Arrays.asList(serializedCodes.split(","));
    }

    /**
     * 합산 점수를 DB 컬럼 자릿수로 반올림해 저장 가능한 집계 엔티티로 변환한다.
     *
     * @param memberId 집계 대상 회원 식별자
     * @param scores 조건별 합산 점수
     * @param calculatedAt 점수 계산 기준 시각
     * @return 결정적인 조건 순서로 정렬한 집계 엔티티
     */
    private List<FoodSearchPreferenceAggregate> toAggregates(
            UUID memberId,
            Map<PreferenceKey, BigDecimal> scores,
            Instant calculatedAt
    ) {
        List<Map.Entry<PreferenceKey, BigDecimal>> entries =
                new ArrayList<>(scores.entrySet());
        entries.sort(Comparator
                .comparing((Map.Entry<PreferenceKey, BigDecimal> entry) ->
                        entry.getKey().type())
                .thenComparing(entry -> entry.getKey().key()));
        return entries.stream()
                .map(entry -> FoodSearchPreferenceAggregate.create(
                        memberId,
                        entry.getKey().type(),
                        entry.getKey().key(),
                        entry.getValue().setScale(STORED_SCORE_SCALE, RoundingMode.HALF_UP),
                        properties.policyVersion(),
                        calculatedAt
                ))
                .toList();
    }

    /**
     * 조건별 점수 Map에서 사용하는 검색 조건 식별자이다.
     *
     * @param type 검색 조건 종류
     * @param key 음식 ID 문자열 또는 검색 조건 코드
     */
    private record PreferenceKey(FoodSearchPreferenceType type, String key) {
    }
}
