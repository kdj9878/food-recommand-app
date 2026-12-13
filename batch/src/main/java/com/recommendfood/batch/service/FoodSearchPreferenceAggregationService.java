package com.recommendfood.batch.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.recommendfood.batch.config.FoodSearchPreferenceAggregationProperties;
import com.recommendfood.batch.config.FoodSearchBehaviorWeightProperties;
import com.recommendfood.batch.config.FoodSearchRepeatDecayProperties;
import com.recommendfood.batch.config.HistoryUsageConsentBatchProperties;
import com.recommendfood.batch.repository.FoodRepository;
import com.recommendfood.batch.repository.FoodRecommendationExposureEventRepository;
import com.recommendfood.batch.repository.FoodSearchPreferenceAggregateRepository;
import com.recommendfood.batch.repository.FoodSearchSessionBatchRepository;
import com.recommendfood.batch.repository.FoodSelectionEventBatchRepository;
import com.recommendfood.batch.repository.MemberHistoryUsageConsentBatchRepository;
import com.recommendfood.common.domain.searchhistory.FoodSearchPreferenceAggregate;
import com.recommendfood.common.domain.searchhistory.FoodSearchPreferenceType;
import com.recommendfood.common.domain.searchhistory.FoodSearchSession;

/**
 * 한 회원의 검색 이력을 조건별 최근성 점수로 집계한다.
 *
 * <p>회원마다 독립된 새 트랜잭션을 사용하여 이전 회원의 완료 결과가 이후 회원의
 * 실패로 롤백되지 않도록 한다.</p>
 */
@Service
public class FoodSearchPreferenceAggregationService {

    private static final int STORED_SCORE_SCALE = 8;
    private static final String CONSENTED = "CONSENTED";

    private final FoodSearchSessionBatchRepository sessionRepository;
    private final FoodSearchPreferenceAggregateRepository aggregateRepository;
    private final FoodRepository foodRepository;
    private final FoodSearchPreferenceAggregationProperties properties;
    private final FoodSearchRepeatDecayProperties repeatDecayProperties;
    private final FoodSearchBehaviorWeightProperties behaviorWeightProperties;
    private final FoodSelectionEventBatchRepository selectionRepository;
    private final FoodRecommendationExposureEventRepository recommendationEventRepository;
    private final MemberHistoryUsageConsentBatchRepository consentRepository;
    private final HistoryUsageConsentBatchProperties consentProperties;

    /**
     * 배치용 회원 검색 선호도 집계 서비스를 생성한다.
     *
     * @param sessionRepository 검색 세션 조회 저장소
     * @param aggregateRepository 집계 결과 저장소
     * @param foodRepository 정확한 음식명 매핑 저장소
     * @param properties 점수 및 배치 설정
     * @param repeatDecayProperties 반복 검색 감쇠 설정
     * @param behaviorWeightProperties 선택 행동 가중치 설정
     * @param selectionRepository 확정 검색 결과 선택 이벤트 저장소
     * @param recommendationEventRepository 추천 결과 선택 이벤트 저장소
     * @param consentRepository 회원별 현재 이력 활용 동의 조회 저장소
     * @param consentProperties 현재 이력 활용 동의 정책 설정
     */
    public FoodSearchPreferenceAggregationService(
            FoodSearchSessionBatchRepository sessionRepository,
            FoodSearchPreferenceAggregateRepository aggregateRepository,
            FoodRepository foodRepository,
            FoodSearchPreferenceAggregationProperties properties,
            FoodSearchRepeatDecayProperties repeatDecayProperties,
            FoodSearchBehaviorWeightProperties behaviorWeightProperties,
            FoodSelectionEventBatchRepository selectionRepository,
            FoodRecommendationExposureEventRepository recommendationEventRepository,
            MemberHistoryUsageConsentBatchRepository consentRepository,
            HistoryUsageConsentBatchProperties consentProperties
    ) {
        this.sessionRepository = sessionRepository;
        this.aggregateRepository = aggregateRepository;
        this.foodRepository = foodRepository;
        this.properties = properties;
        this.repeatDecayProperties = repeatDecayProperties;
        this.behaviorWeightProperties = behaviorWeightProperties;
        this.selectionRepository = selectionRepository;
        this.recommendationEventRepository = recommendationEventRepository;
        this.consentRepository = consentRepository;
        this.consentProperties = consentProperties;
    }

    /**
     * 회원의 검색 이력을 지정한 기준 시각으로 다시 집계한다.
     *
     * @param memberId 집계 대상 회원 식별자
     * @param calculatedAt 전체 Job이 공유하는 점수 계산 기준 시각
     * @return 저장한 조건별 집계 결과 개수
     */
    @Transactional(
            propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED
    )
    public int aggregate(UUID memberId, Instant calculatedAt) {
        if (!hasCurrentConsent(memberId)) {
            // 대상 조회 이후 철회됐거나 기존에 남은 결과가 있는 회원을 즉시 정리
            aggregateRepository.deleteAllAggregationResults(memberId);
            BatchProcessingRecorder.add(Map.of("processedMembers", 1L, "consentExcludedMembers", 1L));
            return 0;
        }
        Instant searchedAt = calculatedAt.minus(properties.lookbackPeriod());
        List<FoodSearchSession> sessions =
                sessionRepository.findAggregationTargets(memberId, searchedAt);
        Map<SearchName, Long> foodIdsByName = findFoodIdsByName(sessions);
        Map<PreferenceKey, BigDecimal> scores = calculateScores(
                sessions,
                foodIdsByName,
                calculatedAt
        );
        addSelectionScores(memberId, searchedAt, calculatedAt, scores);
        List<FoodSearchPreferenceAggregate> aggregates =
                toAggregates(memberId, scores, calculatedAt);

        if (!hasCurrentConsent(memberId)) {
            // 계산 중 철회된 회원의 결과가 다시 저장되지 않도록 저장 직전 재검증
            aggregateRepository.deleteAllAggregationResults(memberId);
            BatchProcessingRecorder.add(Map.of("processedMembers", 1L, "consentExcludedMembers", 1L));
            return 0;
        }

        aggregateRepository.deleteAggregationResults(
                memberId,
                properties.policyVersion()
        );
        aggregateRepository.saveAll(aggregates);
        BatchProcessingRecorder.add(Map.of("processedMembers", 1L, "savedAggregates", (long) aggregates.size()));
        return aggregates.size();
    }

    /**
     * 회원이 배치 실행 시점의 현재 동의 정책에 동의했는지 확인한다.
     *
     * @param memberId 확인할 회원 식별자
     * @return 현재 정책에 동의한 회원이면 {@code true}
     */
    private boolean hasCurrentConsent(UUID memberId) {
        return consentRepository.existsByMemberIdAndStateAndPolicyVersion(
                memberId,
                CONSENTED,
                consentProperties.policyVersion()
        );
    }

    /**
     * 검색 세션의 고유 검색어와 정확히 일치하는 음식 ID를 조회한다.
     */
    private Map<SearchName, Long> findFoodIdsByName(List<FoodSearchSession> sessions) {
        Set<String> names = sessions.stream()
                .filter(session -> "ko".equals(session.getQueryLocale()))
                .map(FoodSearchSession::getNormalizedQuery)
                .filter(query -> !query.isEmpty())
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Map<SearchName, Long> matches = new LinkedHashMap<>();
        if (!names.isEmpty()) {
            foodRepository.findAllByNormalizedNameIn(names).forEach(food ->
                    matches.merge(new SearchName("ko", normalizeFoodName(food.getName())), food.getId(), Math::min));
        }
        Set<String> japaneseNames = sessions.stream()
                .filter(session -> "ja".equals(session.getQueryLocale()))
                .map(FoodSearchSession::getNormalizedQuery)
                .filter(query -> !query.isEmpty())
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (!japaneseNames.isEmpty()) {
            var candidates = foodRepository.findJapaneseNamesIn(japaneseNames).stream().collect(Collectors.groupingBy(
                    FoodRepository.JapaneseNameMatch::getNormalizedTerm,
                    Collectors.mapping(FoodRepository.JapaneseNameMatch::getFoodId, Collectors.toSet())));
            candidates.forEach((name, ids) -> {
                // 같은 별칭이 여러 음식을 가리키면 임의 음식 점수로 전환하지 않는 모호성 보존
                if (ids.size() == 1) matches.put(new SearchName("ja", name), ids.iterator().next());
            });
        }
        return matches;
    }

    private record SearchName(String locale, String query) {}

    /**
     * 모든 검색 세션의 조건별 점수를 합산한다.
     */
    private Map<PreferenceKey, BigDecimal> calculateScores(
            List<FoodSearchSession> sessions,
            Map<SearchName, Long> foodIdsByName,
            Instant calculatedAt
    ) {
        Map<PreferenceKey, BigDecimal> scores = new LinkedHashMap<>();
        Map<PreferenceKey, RepeatState> repeatStates = new LinkedHashMap<>();
        for (FoodSearchSession session : sessions) {
            Long foodId = foodIdsByName.get(new SearchName(session.getQueryLocale(), session.getNormalizedQuery()));
            if (foodId != null) {
                addScore(
                        scores,
                        FoodSearchPreferenceType.FOOD,
                        foodId.toString(),
                        session.getSearchedAt(),
                        calculatedAt,
                        repeatStates
                );
            }
            addScores(
                    scores,
                    FoodSearchPreferenceType.CUISINE_TYPE,
                    codes(session.getCuisineTypeCodes()),
                    session.getSearchedAt(),
                    calculatedAt,
                    repeatStates
            );
            addScores(
                    scores,
                    FoodSearchPreferenceType.CATEGORY,
                    codes(session.getCategoryCodes()),
                    session.getSearchedAt(),
                    calculatedAt,
                    repeatStates
            );
            addScores(
                    scores,
                    FoodSearchPreferenceType.TAG,
                    codes(session.getTagCodes()),
                    session.getSearchedAt(),
                    calculatedAt,
                    repeatStates
            );
        }
        return scores;
    }

    private void addSelectionScores(
            UUID memberId,
            Instant from,
            Instant calculatedAt,
            Map<PreferenceKey, BigDecimal> scores
    ) {
        selectionRepository
                .findAllByMemberIdAndOccurredAtGreaterThanEqualOrderByOccurredAtAscIdAsc(
                        memberId,
                        from
                )
                .forEach(event -> addBehaviorScore(
                        scores,
                        event.getFoodId(),
                        event.getOccurredAt(),
                        calculatedAt,
                        behaviorWeightProperties.searchSelectionWeight()
                ));
        recommendationEventRepository
                .findAllByMemberIdAndSelectedAtGreaterThanEqualOrderBySelectedAtAscIdAsc(
                        memberId,
                        from
                )
                .forEach(event -> addBehaviorScore(
                        scores,
                        event.getFoodId(),
                        event.getSelectedAt(),
                        calculatedAt,
                        behaviorWeightProperties.recommendationSelectionWeight()
                ));
    }

    private void addBehaviorScore(
            Map<PreferenceKey, BigDecimal> scores,
            long foodId,
            Instant occurredAt,
            Instant calculatedAt,
            BigDecimal baseScore
    ) {
        Duration elapsed = Duration.between(occurredAt, calculatedAt);
        if (elapsed.isNegative()) {
            elapsed = Duration.ZERO;
        }
        double weight = Math.pow(
                0.5,
                seconds(elapsed) / seconds(properties.halfLife())
        );
        scores.merge(
                new PreferenceKey(FoodSearchPreferenceType.FOOD, Long.toString(foodId)),
                baseScore.multiply(BigDecimal.valueOf(weight)),
                BigDecimal::add
        );
    }

    /**
     * 여러 검색 조건 키에 같은 검색 세션 기여 점수를 더한다.
     */
    private void addScores(
            Map<PreferenceKey, BigDecimal> scores,
            FoodSearchPreferenceType type,
            Collection<String> keys,
            Instant searchedAt,
            Instant calculatedAt,
            Map<PreferenceKey, RepeatState> repeatStates
    ) {
        if (keys.isEmpty()) {
            return;
        }
        keys.forEach(key -> addScore(
                scores,
                type,
                key,
                searchedAt,
                calculatedAt,
                repeatStates
        ));
    }

    /**
     * 단일 검색 조건 키에 검색 세션 기여 점수를 더한다.
     */
    private void addScore(
            Map<PreferenceKey, BigDecimal> scores,
            FoodSearchPreferenceType type,
            String key,
            Instant searchedAt,
            Instant calculatedAt,
            Map<PreferenceKey, RepeatState> repeatStates
    ) {
        PreferenceKey preferenceKey = new PreferenceKey(type, key);
        int repetition = repetition(preferenceKey, searchedAt, repeatStates);
        BigDecimal decay = repeatDecayProperties.rate().pow(repetition);
        scores.merge(
                preferenceKey,
                calculateContribution(type, searchedAt, calculatedAt)
                        .multiply(decay),
                BigDecimal::add
        );
    }

    private int repetition(
            PreferenceKey key,
            Instant searchedAt,
            Map<PreferenceKey, RepeatState> repeatStates
    ) {
        RepeatState previous = repeatStates.get(key);
        int repetition = 0;
        if (previous != null) {
            Duration interval = Duration.between(previous.searchedAt(), searchedAt);
            if (!interval.isNegative()
                    && interval.compareTo(repeatDecayProperties.window()) <= 0) {
                repetition = previous.repetition() + 1;
            }
        }
        repeatStates.put(key, new RepeatState(searchedAt, repetition));
        return repetition;
    }

    /**
     * 기본 점수에 설정된 반감기를 적용한다.
     */
    private BigDecimal calculateContribution(
            FoodSearchPreferenceType type,
            Instant searchedAt,
            Instant calculatedAt
    ) {
        Duration elapsed = Duration.between(searchedAt, calculatedAt);
        if (elapsed.isNegative()) {
            elapsed = Duration.ZERO;
        }
        if (elapsed.compareTo(properties.lookbackPeriod()) > 0) {
            return BigDecimal.ZERO;
        }
        double elapsedSeconds = seconds(elapsed);
        double halfLifeSeconds = seconds(properties.halfLife());
        double weight = Math.pow(0.5, elapsedSeconds / halfLifeSeconds);
        return baseScore(type).multiply(BigDecimal.valueOf(weight));
    }

    /**
     * 조건 종류의 설정상 기본 점수를 반환한다.
     */
    private BigDecimal baseScore(FoodSearchPreferenceType type) {
        return switch (type) {
            case FOOD -> properties.foodBaseScore();
            case CUISINE_TYPE -> properties.cuisineTypeBaseScore();
            case CATEGORY -> properties.categoryBaseScore();
            case TAG -> properties.tagBaseScore();
        };
    }

    /**
     * 합산 점수를 저장 가능한 집계 엔티티 목록으로 변환한다.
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
     * 직렬화된 검색 조건 코드를 개별 코드로 복원한다.
     */
    private List<String> codes(String serializedCodes) {
        return serializedCodes.isEmpty()
                ? List.of()
                : Arrays.asList(serializedCodes.split(","));
    }

    /**
     * 음식명을 검색 세션과 비교할 정규화 문자열로 변환한다.
     */
    private String normalizeFoodName(String name) {
        return Normalizer.normalize(name, Normalizer.Form.NFKC)
                .strip()
                .replaceAll("\\s+", " ")
                .toLowerCase(Locale.ROOT);
    }

    /**
     * 나노초 정밀도를 보존해 기간을 초 단위 실수로 변환한다.
     */
    private double seconds(Duration duration) {
        return duration.getSeconds() + duration.getNano() / 1_000_000_000.0;
    }

    /**
     * 조건별 점수 Map의 검색 조건 식별자이다.
     */
    private record PreferenceKey(FoodSearchPreferenceType type, String key) {
    }

    private record RepeatState(Instant searchedAt, int repetition) {
    }
}
