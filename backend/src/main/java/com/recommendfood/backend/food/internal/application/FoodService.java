package com.recommendfood.backend.food.internal.application;

import static com.recommendfood.common.utils.TextUtils.isBlank;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.recommendfood.backend.food.FoodCatalog;
import com.recommendfood.backend.food.internal.records.FoodRecommendationSummary;
import com.recommendfood.backend.food.FoodSummary;
import com.recommendfood.backend.food.MukbangVideoSummary;
import com.recommendfood.backend.food.internal.repository.FoodRepository;
import com.recommendfood.backend.food.internal.repository.MukbangVideoRepository;
import com.recommendfood.backend.searchhistory.FoodSearchPreferenceCandidate;
import com.recommendfood.backend.searchhistory.FoodSearchPreferenceScoreProvider;
import com.recommendfood.common.domain.Food;
import com.recommendfood.common.localization.ContentLanguage;
import com.recommendfood.common.localization.JapaneseSearchNormalizer;
import com.recommendfood.backend.common.localization.ContentLanguageUnavailableException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 음식 데이터를 처리하는 서비스 클래스.
 * <p>
 * FoodCatalog 인터페이스를 구현하며, 음식 추천 및 특정 ID 리스트에 해당하는 음식을 조회하는 기능을 제공한다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FoodService implements FoodCatalog {

    private final JapaneseFoodQueryService japaneseFoods;

    private final FoodRepository foodRepository;
    private final MukbangVideoRepository mukbangVideoRepository;
    private final FoodSummaryMapper foodSummaryMapper;
    private final FoodSearchPreferenceScoreProvider preferenceScoreProvider;
    private final PersonalizedFoodRecommendationProperties personalizedProperties;
    private final PersonalizedFoodRecommendationMetrics personalizedMetrics;

    /**
     * 요청된 조건에 따라 랜덤한 음식 추천 목록을 반환하는 메서드.
     * <p>
     * 이 메서드는 특정 요리 유형 코드 또는 카테고리 코드 조건에 맞는 음식을 랜덤하게 검색하여 추천한다.
     * 조건이 없을 경우 전체 음식에서 무작위 후보를 조회한다.
     * 반환된 음식 정보는 카테고리, 이름, 간단한 설명 등의 정보를 포함한다.
     * </p>
     *
     * @param limit 반환할 추천 음식의 최대 개수. 최소값은 1이며, 이 값이 0 이하인 경우 처리되지 않는다.
     *              최대값은 호출자 측에서 제약을 설정할 수 있다.
     * @param cuisineTypeCodes 추천 음식의 요리 유형을 지정하는 {@code String} 타입의 코드 집합.
     *                     예: "KR", "US", "JP".
     *                     null 또는 빈 값일 경우 요리 유형 조건 없이 검색한다.
     * @param categoryCodes 추천 음식의 카테고리를 지정하는 {@code String} 타입의 코드 집합.
     *                      예: "BBQ", "SEAFOOD".
     *                      null 또는 빈 값일 경우 카테고리 조건 없이 검색한다.
     * @return 요청된 조건과 개수에 맞는 추천 음식 목록.
     *         반환된 각 음식 정보는 {@code FoodRecommendationSummary} 객체로 제공된다.
     *         조건에 맞는 음식이 없을 경우 빈 목록을 반환한다.
     */
    @Transactional(readOnly = true)
    public List<FoodRecommendationSummary> getRecommendedFoods(
            int limit,
            Set<String> cuisineTypeCodes,
            Set<String> categoryCodes
    ) {
        return findRandomCandidateFoods(limit, cuisineTypeCodes, categoryCodes).stream()
                .map(foodSummaryMapper::toRecommendationSummary)
                .toList();
    }

    /**
     * 회원의 검색 선호도 점수로 후보를 재정렬해 개인화 추천 목록을 반환한다.
     *
     * <p>최종 반환 개수보다 넓은 무작위 후보군을 한 번 조회하고, 회원 선호도를 요청당
     * 한 번만 읽어 모든 후보를 평가한다. 점수가 높을수록 먼저 반환하며 동점이면 음식
     * ID 오름차순으로 정렬한다.</p>
     *
     * @param memberId 추천을 요청한 회원 식별자
     * @param limit 반환할 추천 음식의 최대 개수
     * @param cuisineTypeCodes 추천 대상 요리 유형 코드 집합
     * @param categoryCodes 추천 대상 카테고리 코드 집합
     * @return 개인화 점수순 추천 음식 목록
     */
    @Transactional(readOnly = true)
    public List<FoodRecommendationSummary> getPersonalizedRecommendedFoods(
            UUID memberId,
            int limit,
            Set<String> cuisineTypeCodes,
            Set<String> categoryCodes
    ) {
        long startedAtNanos = System.nanoTime();
        if (!personalizedProperties.enabled()) {
            log.debug("개인화 추천이 비활성화되어 무작위 추천으로 대체합니다.");
            List<FoodRecommendationSummary> recommendations =
                    getRecommendedFoods(limit, cuisineTypeCodes, categoryCodes);
            personalizedMetrics.recordDisabledFallback(
                    startedAtNanos,
                    recommendations.size()
            );
            return recommendations;
        }
        int candidatePoolSize =
                Math.multiplyExact(limit, personalizedProperties.candidatePoolMultiplier());
        List<Food> candidates =
                findPersonalizedCandidateFoods(
                        candidatePoolSize,
                        cuisineTypeCodes,
                        categoryCodes
        );
        if (candidates.isEmpty()) {
            personalizedMetrics.recordEmpty(startedAtNanos);
            return List.of();
        }
        List<FoodSearchPreferenceCandidate> scoringCandidates = candidates.stream()
                .map(this::toScoringCandidate)
                .toList();
        Map<Long, BigDecimal> scores;
        try {
            scores = preferenceScoreProvider.calculateScores(memberId, scoringCandidates);
        } catch (RuntimeException exception) {
            if (!personalizedProperties.fallbackEnabled()) {
                personalizedMetrics.recordFailure(startedAtNanos, candidates.size());
                throw exception;
            }
            log.warn(
                    "개인화 추천 점수 계산에 실패하여 기존 후보 순서로 대체합니다. "
                            + "candidateCount={}, reason={}",
                    candidates.size(),
                    exception.getClass().getSimpleName()
            );
            List<FoodRecommendationSummary> recommendations = candidates.stream()
                    .limit(limit)
                    .map(foodSummaryMapper::toRecommendationSummary)
                    .toList();
            personalizedMetrics.recordFailureFallback(
                    startedAtNanos,
                    candidates.size(),
                    recommendations.size()
            );
            return recommendations;
        }

        List<FoodRecommendationSummary> recommendations = candidates.stream()
                .sorted(Comparator
                        .comparing(
                                (Food food) -> scores.getOrDefault(
                                        food.getId(),
                                        BigDecimal.ZERO
                                ),
                                Comparator.reverseOrder()
                        )
                        .thenComparing(Food::getId))
                .limit(limit)
                .map(foodSummaryMapper::toRecommendationSummary)
                .toList();
        log.debug(
                "검색 이력 기반 개인화 추천을 완료했습니다. candidateCount={}, resultCount={}",
                candidates.size(),
                recommendations.size()
        );
        personalizedMetrics.recordSuccess(
                startedAtNanos,
                candidates.size(),
                recommendations.size()
        );
        return recommendations;
    }

    /**
     * 전체 {@code ORDER BY RAND()} 없이 개인화 점수 계산 후보 구간을 선택한다.
     *
     * <p>필터 결과 개수를 조회한 뒤 ID 오름차순 결과의 시작 위치만 무작위로 정한다.
     * 선택된 ID의 음식과 태그는 fetch join 한 번으로 읽고 최초 ID 순서를 복원한다.</p>
     *
     * @param limit 점수를 계산할 최대 후보 개수
     * @param cuisineTypeCodes 추천 대상 요리 유형 코드
     * @param categoryCodes 추천 대상 카테고리 코드
     * @return 태그까지 초기화된 개인화 추천 후보
     */
    private List<Food> findPersonalizedCandidateFoods(
            int limit,
            Set<String> cuisineTypeCodes,
            Set<String> categoryCodes
    ) {
        List<String> normalizedCuisineTypes = queryCodes(
                cuisineTypeCodes,
                "__NO_CUISINE_TYPE_FILTER__"
        );
        List<String> normalizedCategories = queryCodes(
                categoryCodes,
                "__NO_CATEGORY_FILTER__"
        );
        int cuisineTypeCount = filterCount(cuisineTypeCodes);
        int categoryCount = filterCount(categoryCodes);
        long total = foodRepository.countPersonalizedCandidates(
                normalizedCuisineTypes,
                cuisineTypeCount,
                normalizedCategories,
                categoryCount
        );
        if (total == 0) {
            return List.of();
        }

        int candidateCount = (int) Math.min(total, limit);
        long maxOffset = total - candidateCount;
        long offset = maxOffset == 0
                ? 0
                : ThreadLocalRandom.current().nextLong(maxOffset + 1);
        List<Long> candidateIds = foodRepository.findPersonalizedCandidateIds(
                normalizedCuisineTypes,
                cuisineTypeCount,
                normalizedCategories,
                categoryCount,
                candidateCount,
                offset
        );
        if (candidateIds.isEmpty()) {
            return List.of();
        }

        Map<Long, Food> foodsById = new HashMap<>();
        foodRepository.findAllPersonalizedCandidatesByIdIn(candidateIds)
                .forEach(food -> foodsById.put(food.getId(), food));
        return candidateIds.stream()
                .map(foodsById::get)
                .filter(java.util.Objects::nonNull)
                .toList();
    }

    /**
     * 선택 필터 코드를 DB IN 조건에 안전하게 전달할 목록으로 변환한다.
     */
    private List<String> queryCodes(Collection<String> codes, String emptySentinel) {
        return codes == null || codes.isEmpty()
                ? List.of(emptySentinel)
                : List.copyOf(codes);
    }

    /**
     * null을 포함한 선택 필터 코드 개수를 반환한다.
     */
    private int filterCount(Collection<String> codes) {
        return codes == null ? 0 : codes.size();
    }

    /**
     * 추천 필터 조합에 맞는 무작위 후보 엔티티를 조회한다.
     *
     * @param limit 조회할 후보의 최대 개수
     * @param cuisineTypeCodes 요리 유형 코드 집합
     * @param categoryCodes 카테고리 코드 집합
     * @return 필터 조건에 맞는 무작위 음식 후보
     */
    private List<Food> findRandomCandidateFoods(
            int limit,
            Set<String> cuisineTypeCodes,
            Set<String> categoryCodes
    ) {
        PageRequest pageRequest = PageRequest.of(0, limit);
        boolean hasCuisineTypeCondition = cuisineTypeCodes != null && !cuisineTypeCodes.isEmpty();
        boolean hasCategoryCondition = categoryCodes != null && !categoryCodes.isEmpty();

        if (hasCuisineTypeCondition && hasCategoryCondition) {
            return foodRepository.findRandomFoodsByCuisineTypeInAndCategoryIn(
                    cuisineTypeCodes,
                    categoryCodes,
                    pageRequest
            );
        }
        if (hasCuisineTypeCondition) {
            return foodRepository.findRandomFoodsByCuisineTypeIn(
                    cuisineTypeCodes,
                    pageRequest
            );
        }
        if (hasCategoryCondition) {
            return foodRepository.findRandomFoodsByCategoryIn(categoryCodes, pageRequest);
        }
        return foodRepository.findRandomFoods(pageRequest);
    }

    /**
     * 음식 엔티티의 원본 코드를 검색 선호도 점수 입력 모델로 변환한다.
     *
     * @param food 변환할 음식 후보 엔티티
     * @return 검색 선호도 점수 계산용 후보
     */
    private FoodSearchPreferenceCandidate toScoringCandidate(Food food) {
        return new FoodSearchPreferenceCandidate(
                food.getId(),
                food.getCuisineType(),
                food.getCategory(),
                Set.copyOf(food.getTags())
        );
    }

    /**
     * 주어진 음식 ID에 해당하는 음식 정보를 조회하고, 요약 형식으로 반환한다.
     *
     * <p>제공된 음식 ID를 기반으로 데이터베이스에서 해당 음식을 검색하고,
     * 결과를 {@code FoodSummary} 객체로 변환하여 반환한다.</p>
     *
     * @param foodId 조회할 음식의 고유 ID.
     *        이 값에 대응하는 음식 정보가 존재하지 않을 경우 예외가 발생한다.
     * @return 음식에 대한 요약 정보를 담은 {@code FoodSummary} 객체.
     *         음식이 존재하지 않을 경우 {@code IllegalArgumentException} 예외를 던진다.
     */
    @Transactional(readOnly = true)
    public FoodSummary getFood(long foodId) {
        return foodRepository.findById(foodId)
                .map(foodSummaryMapper::toSummary)
                .orElseThrow(() -> new IllegalArgumentException("음식 정보를 찾을 수 없습니다."));
    }

    /**
     * 음식 ID에 대응하는 일본어 상세 정보를 반환한다.
     *
     * <p>일본어 선택 콘텐츠가 없으면 영상은 빈 목록, 레시피는 null이다.</p>
     *
     * @param foodId 조회할 음식 ID
     * @param language 표시 언어. {@link ContentLanguage#JAPANESE}만 허용하며 null 불가
     * @return 일본어 검수본으로 조립한 음식 상세 정보
     * @throws IllegalArgumentException 언어가 null 또는 일본어가 아니거나 음식이 존재하지 않는 경우
     * @throws ContentLanguageUnavailableException 필요한 일본어 핵심 검수본이 없는 경우
     */
    @Transactional(readOnly = true)
    public FoodSummary getFood(long foodId, ContentLanguage language) {
        if (language == null) throw new IllegalArgumentException("표시 언어가 지정되어있지 않습니다.");
        if (language != ContentLanguage.JAPANESE) throw new IllegalArgumentException("지원하지 않는 언어입니다. language=" + language);
        Food food = foodRepository.findById(foodId)
                .orElseThrow(() -> new IllegalArgumentException("음식 정보를 찾을 수 없습니다."));
        return japaneseFoods.details(List.of(food)).getFirst();
    }

    /**
     * 선택된 추천 목록을 ID와 순서를 유지한 일본어 검수본으로 변환한다.
     *
     * <p>제공할 수 없는 추천의 노출 이력이 남지 않도록 노출 기록 전에 완료해야 한다.</p>
     *
     * @param selected 최종 선택된 추천 목록
     * @return 동일한 ID·순서의 일본어 요약. 입력이 비어 있으면 빈 목록
     * @throws ContentLanguageUnavailableException 선택된 음식이 삭제되었거나 필요한 검수본이 없는 경우
     */
    @Transactional(readOnly = true)
    public List<FoodRecommendationSummary> japaneseRecommendations(List<FoodRecommendationSummary> selected) {
        if (selected.isEmpty()) return List.of();
        // TODO: selected가 최종 선택된 추천 목록이라면 아래의 findAllByIdIn 호출은 불필요하게 느껴진다. 추천 목록이 이미 DB에서 조회된 상태라면, 일본어 검수본만 조회하면 된다.
        var byId = foodRepository.findAllByIdIn(selected.stream().map(FoodRecommendationSummary::id).toList()).stream()
                .collect(Collectors.toMap(Food::getId, Function.identity()));
        var foods = selected.stream().map(item -> {
            Food food = byId.get(item.id());
            if (food == null) throw new ContentLanguageUnavailableException();
            return food;
        }).toList();
        return japaneseFoods.recommendations(foods);
    }

    /**
     * 주어진 검색 조건에 따라 음식 목록을 조회하고 요약 정보를 반환하는 메서드.
     *
     * <p>이 메서드는 음식 이름, 요리 유형 코드, 카테고리 코드, 태그 조건에 따라 음식을 필터링하며,
     * 조건을 모두 충족하는 음식의 요약 정보를 개수 제한 없이 반환한다. 조건이 주어지지 않을 경우
     * 기본적으로 모든 음식 목록을 반환한다.</p>
     *
     * @param query 음식 이름으로 검색할 문자열. null이거나 공백일 경우 이름 조건을 무시한다.
     * @param cuisineTypeCodes 음식을 필터링할 요리 유형 코드의 집합. null이거나 비어 있는 경우 요리 유형 조건을 무시한다.
     * @param categoryCodes 음식을 필터링할 카테고리 코드의 집합. null이거나 비어 있는 경우 카테고리 조건을 무시한다.
     * @param tagCodes 음식을 필터링할 태그 코드의 집합. null이거나 비어 있는 경우 태그 조건을 무시한다.
     * @return 조건에 일치하는 음식의 {@code FoodRecommendationSummary} 객체 리스트.
     *         조건에 맞는 음식이 없을 경우 빈 리스트를 반환한다.
     */
    @Transactional(readOnly = true)
    public List<FoodRecommendationSummary> searchFoods(
            String query,
            Set<String> cuisineTypeCodes,
            Set<String> categoryCodes,
            Set<String> tagCodes
    ) {
        return searchFoods(query, cuisineTypeCodes, categoryCodes, tagCodes, ContentLanguage.KOREAN);
    }

    /**
     * 요청 언어의 음식 이름과 별칭으로 음식을 검색한다.
     *
     * <p>한국어는 기존 이름순 전체 반환을 유지한다. 일본어는 정규화된 이름·별칭을
     * 리터럴 부분 검색하고 읽기 정렬키·음식 ID 순으로 최대 20개를 반환한다.</p>
     *
     * @param query 검색어. null 또는 빈 문자열은 이름 조건 생략
     * @param cuisineTypeCodes 하나 이상 일치할 요리 유형 코드. null 또는 빈 집합은 조건 생략
     * @param categoryCodes 하나 이상 일치할 카테고리 코드. null 또는 빈 집합은 조건 생략
     * @param tagCodes 모두 일치해야 하는 태그 코드. null 또는 빈 집합은 조건 생략
     * @param language 검색 언어. 일본어 이외의 값과 null은 기존 한국어 처리 사용
     * @return 조건에 맞는 음식 요약. 일치하는 음식이 없으면 빈 목록
     * @throws IllegalArgumentException 일본어 검색어 또는 정규화 결과가 100자를 초과한 경우
     * @throws ContentLanguageUnavailableException 필요한 일본어 핵심 검수본이 없는 경우
     */
    @Transactional(readOnly = true)
    public List<FoodRecommendationSummary> searchFoods(String query, Set<String> cuisineTypeCodes,
            Set<String> categoryCodes, Set<String> tagCodes, ContentLanguage language) {
        boolean japanese = language == ContentLanguage.JAPANESE;
        String keyword = japanese ? japaneseKeyword(query) : normalizeSearchCondition(query);
        List<String> normalizedCuisineTypeCodes = normalizeCodes(cuisineTypeCodes);
        List<String> normalizedCategoryCodes = normalizeCodes(categoryCodes);
        List<String> normalizedTagCodes = normalizeCodes(tagCodes);
        int cuisineTypeCount = normalizedCuisineTypeCodes.size();
        int categoryCount = normalizedCategoryCodes.size();
        int tagCount = normalizedTagCodes.size();
        List<String> queryCuisineTypeCodes = cuisineTypeCount == 0 ? List.of("__NO_CUISINE_TYPE_FILTER__") : normalizedCuisineTypeCodes;
        List<String> queryCategoryCodes = categoryCount == 0 ? List.of("__NO_CATEGORY_FILTER__") : normalizedCategoryCodes;
        List<String> queryTagCodes = tagCount == 0 ? List.of("__NO_TAG_FILTER__") : normalizedTagCodes;

        if (japanese) japaneseFoods.requireReadyCatalog();
        List<Food> source = japanese
                ? foodRepository.searchJapaneseFoods(keyword, queryCuisineTypeCodes, cuisineTypeCount,
                        queryCategoryCodes, categoryCount, queryTagCodes, tagCount, PageRequest.of(0, 20))
                : foodRepository.searchFoods(
                        keyword,
                        queryCuisineTypeCodes,
                        cuisineTypeCount,
                        queryCategoryCodes,
                        categoryCount,
                        queryTagCodes,
                        tagCount,
                        Pageable.unpaged()
                );
        List<FoodRecommendationSummary> foods = japanese ? japaneseFoods.recommendations(source) : source.stream()
                .map(foodSummaryMapper::toRecommendationSummary)
                .toList();
        log.debug("음식을 검색했습니다. keywordLength={}, cuisineTypeCount={}, categoryCount={}, tagCount={}, resultCount={}",
                keyword.length(),
                cuisineTypeCount,
                categoryCount,
                tagCount,
                foods.size()
        );
        return foods;
    }

    /**
     * 검색 목록과 같은 이름·요리 유형·카테고리·태그 조건의 전체 일치 건수를 반환한다.
     * 음식 목록을 로딩하지 않고 집계하며 검색 이력은 기록하지 않는다.
     *
     * @return 조건이 없으면 전체 음식 수, 일치하는 음식이 없으면 0
     */
    @Transactional(readOnly = true)
    public long countSearchFoods(String query, Set<String> cuisineTypeCodes,
            Set<String> categoryCodes, Set<String> tagCodes) {
        return countSearchFoods(query, cuisineTypeCodes, categoryCodes, tagCodes, ContentLanguage.KOREAN);
    }

    /**
     * 언어별 검색 목록과 동일한 조건에 맞는 전체 음식 수를 조회한다.
     *
     * @param query 검색어. null 또는 빈 문자열은 이름 조건 생략
     * @param cuisineTypeCodes 하나 이상 일치할 요리 유형 코드. null 또는 빈 집합은 조건 생략
     * @param categoryCodes 하나 이상 일치할 카테고리 코드. null 또는 빈 집합은 조건 생략
     * @param tagCodes 모두 일치해야 하는 태그 코드. null 또는 빈 집합은 조건 생략
     * @param language 검색 언어. 일본어 이외의 값과 null은 기존 한국어 처리 사용
     * @return 목록의 반환 개수 제한을 적용하지 않은 전체 일치 수
     * @throws IllegalArgumentException 일본어 검색어 또는 정규화 결과가 100자를 초과한 경우
     * @throws ContentLanguageUnavailableException 일본어 음식 검수본이 없는 경우
     */
    @Transactional(readOnly = true)
    public long countSearchFoods(String query, Set<String> cuisineTypeCodes,
            Set<String> categoryCodes, Set<String> tagCodes, ContentLanguage language) {
        List<String> cuisineTypes = normalizeCodes(cuisineTypeCodes);
        List<String> categories = normalizeCodes(categoryCodes);
        List<String> tags = normalizeCodes(tagCodes);
        if (language == ContentLanguage.JAPANESE) {
            japaneseFoods.requireReadyCatalog();
            return foodRepository.countJapaneseFoods(japaneseKeyword(query),
                    cuisineTypes.isEmpty() ? List.of("__NO_CUISINE_TYPE_FILTER__") : cuisineTypes, cuisineTypes.size(),
                    categories.isEmpty() ? List.of("__NO_CATEGORY_FILTER__") : categories, categories.size(),
                    tags.isEmpty() ? List.of("__NO_TAG_FILTER__") : tags, tags.size());
        }
        return foodRepository.countSearchFoods(
                normalizeSearchCondition(query),
                cuisineTypes.isEmpty() ? List.of("__NO_CUISINE_TYPE_FILTER__") : cuisineTypes,
                cuisineTypes.size(),
                categories.isEmpty() ? List.of("__NO_CATEGORY_FILTER__") : categories,
                categories.size(),
                tags.isEmpty() ? List.of("__NO_TAG_FILTER__") : tags,
                tags.size()
        );
    }

    private String normalizeSearchCondition(String value) {
        return value == null ? "" : value.trim();
    }

    private String japaneseKeyword(String value) {
        String normalized = JapaneseSearchNormalizer.normalize(value);
        if ((value != null && value.strip().length() > 100) || normalized.length() > 100) {
            throw new IllegalArgumentException("検索語は100文字以内で入力してください。");
        }
        return normalized.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }

    private List<String> normalizeCodes(Set<String> codes) {
        if (codes == null || codes.isEmpty()) {
            return List.of();
        }
        return codes.stream()
                .map(this::normalizeSearchCondition)
                .filter(code -> !code.isBlank())
                .distinct()
                .toList();
    }

    /**
     * 주어진 ID 목록에 해당하는 음식 정보를 조회하는 메서드.
     *
     * <p>
     * 전달된 음식 ID 리스트를 기반으로 데이터베이스에서 해당하는 음식 정보를 검색하고,
     * 각 음식 정보를 요약 형식의 {@code FoodSummary} 객체로 변환하여 반환한다.
     * ID 리스트가 비어 있는 경우 빈 리스트를 반환한다.
     * </p>
     *
     * @param ids 조회할 음식의 고유 ID 리스트. 비어 있는 경우 빈 결과를 반환한다.
     * @return 조회된 음식 정보를 담은 {@code FoodSummary} 객체 리스트.
     *         해당 ID에 일치하는 음식 데이터가 없을 경우 빈 리스트를 반환한다.
     */
    @Override
    @Transactional(readOnly = true)
    public List<FoodSummary> findFoodsByIds(List<Long> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }

        return foodRepository.findAllByIdIn(ids).stream()
                .map(foodSummaryMapper::toSummary)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<FoodSummary> findFoodsByIds(List<Long> ids, ContentLanguage language) {
        if (language != ContentLanguage.JAPANESE) return findFoodsByIds(ids);
        if (ids.isEmpty()) return List.of();
        return japaneseFoods.details(foodRepository.findAllByIdIn(ids));
    }

    /**
     * 요청 언어에 맞는 음식 영상을 조회한다.
     *
     * @param foodId 조회할 음식 ID
     * @param sort 대소문자 구분 없는 latest·likes·views 정렬 기준. null·공백·미지원 값은 latest
     * @param page 원본 영상의 0부터 시작하는 페이지 번호
     * @param size 원본 영상의 양수 페이지 크기. HTTP 경계의 최대 50건 제한은 호출자가 적용
     * @param language 표시 언어. 일본어 이외의 값과 null은 기존 한국어 처리 사용
     * @return 기존 공개 조건의 원본 영상과 표시 언어별 경과 시간·횟수. 제목·제작자·URL은 원문 유지하며,
     *         공개 가능한 영상이 없거나 음식 ID가 존재하지 않으면 빈 목록
     * @throws IllegalArgumentException page가 음수이거나 size가 1 미만인 경우
     */
    @Transactional(readOnly = true)
    public List<MukbangVideoSummary> getMukbangVideos(long foodId, String sort, int page, int size,
            ContentLanguage language) {
        return findMukbangVideos(foodId, sort, page, size, language);
    }

    /**
     * 특정 음식 ID에 해당하는 먹방 비디오 목록을 조회하는 메서드.
     * <p>
     * 주어진 음식 ID를 기준으로 관련된 먹방 비디오를 찾아 반환한다.
     * 반환된 목록의 각 항목은 제목, 제작자, 업로드 경과 시간, 좋아요 수, 조회 수, 썸네일 URL, 비디오 URL 등의 정보를 포함한다.
     * </p>
     *
     * @param foodId 조회할 음식의 고유 ID. 해당 ID를 기반으로 먹방 비디오 목록을 검색한다.
     * @param sort 대소문자 구분 없는 latest·likes·views 정렬 기준. null·공백·미지원 값은 latest
     * @param page 0부터 시작하는 페이지 번호
     * @param size 양수 페이지 크기. HTTP 경계의 최대 50건 제한은 호출자가 적용
     * @return {@code MukbangVideoSummary} 객체 리스트로 구성된 먹방 비디오 목록.
     *         경과 시간·횟수는 한국어이며 공개 가능한 영상이 없거나 음식 ID가 존재하지 않으면 빈 목록
     * @throws IllegalArgumentException page가 음수이거나 size가 1 미만인 경우
     */
    @Transactional(readOnly = true)
    public List<MukbangVideoSummary> getMukbangVideos(long foodId, String sort, int page, int size) {
        return findMukbangVideos(foodId, sort, page, size, ContentLanguage.KOREAN);
    }

    /**
     * 공개 심사·증거 유효기간 조건을 정렬·페이징 전에 적용하는 공통 영상 조회.
     *
     * <p>일본어 요청도 한국 서비스의 원본 영상을 공유하며 경과 시간·횟수만 현지화한다.
     * 음식 존재 여부를 별도로 검사하지 않아 존재하지 않는 ID도 빈 목록이 된다.</p>
     *
     * @param foodId 영상이 연결된 음식 ID
     * @param sort 정렬 기준. null·공백·미지원 값은 최신순
     * @param page 0부터 시작하는 페이지 번호
     * @param size 양수 페이지 크기. 웹 계층의 상한 검증은 이 메서드에서 수행하지 않음
     * @param language 표시 언어. 일본어 이외의 값과 null은 한국어
     * @return 공개 조건을 통과한 해당 페이지의 원본 영상 요약
     * @throws IllegalArgumentException page가 음수이거나 size가 1 미만인 경우
     */
    private List<MukbangVideoSummary> findMukbangVideos(long foodId, String sort, int page, int size,
            ContentLanguage language) {
        MukbangVideoSort videoSort = MukbangVideoSort.from(sort, foodId);
        PageRequest pageRequest = PageRequest.of(page, size, videoSort.toSort());
        List<MukbangVideoSummary> videos = mukbangVideoRepository
                .findPublishableByFoodId(foodId, foodSummaryMapper.videoEvidenceCutoff(), pageRequest).stream()
                .map(video -> language == ContentLanguage.JAPANESE
                        ? foodSummaryMapper.toMukbangVideoSummary(video, language)
                        : foodSummaryMapper.toMukbangVideoSummary(video))
                .toList();
        log.debug("먹방 동영상을 조회했습니다. foodId={}, sort={}, page={}, size={}, resultCount={}",
                foodId,
                videoSort,
                page,
                size,
                videos.size()
        );
        return videos;
    }

    /**
     * 먹방 비디오의 정렬 기준을 정의하는 열거형.
     * <p>
     * 이 열거형은 먹방 비디오를 정렬할 때 사용 가능한 기준을 정의한다.
     * 각 기준은 먹방 비디오의 업로드 시점, 좋아요 수, 조회 수 등에 따라 다르게 정렬될 수 있다.
     * </p>
     */
    private enum MukbangVideoSort {
        LATEST,
        LIKES,
        VIEWS;

        /**
         * 문자열 값을 기반으로 {@code MukbangVideoSort} 열거형 값을 반환하는 메서드.
         * <p>
         * 주어진 문자열 값을 대문자로 변환한 후 해당하는 열거형 값으로 변환한다.
         * 만약 값이 {@code null}, 공백 문자열, 또는 유효하지 않은 값인 경우 기본값으로 {@code LATEST}를 반환한다.
         * </p>
         *
         * @param value 정렬 기준을 나타내는 문자열 값. 유효한 값은 "LATEST", "LIKES", "VIEWS"로 구성된다.
         *              대소문자 구분 없이 처리된다.
         * @param foodId 유효하지 않은 정렬값의 로그에 사용할 음식 ID
         * @return 주어진 값에 해당하는 {@code MukbangVideoSort} 열거형 값.
         *         유효하지 않은 값의 경우 기본값 {@code LATEST}를 반환한다.
         */
        private static MukbangVideoSort from(String value, long foodId) {
            if (isBlank(value)) {
                return LATEST;
            }

            try {
                return MukbangVideoSort.valueOf(value.toUpperCase());
            } catch (IllegalArgumentException ignored) {
                log.debug("먹방 동영상 정렬값이 유효하지 않아 기본값을 사용합니다. foodId={}, sort={}", foodId, value);
                return LATEST;
            }
        }

        /**
         * 열거형 값에 따라 정렬 기준을 생성하여 반환하는 메서드.
         * <p>
         * {@code MukbangVideoSort} 열거형 값에 따라 정렬 객체를 생성한다.
         * 정렬 기준은 업로드 시점, 좋아요 수, 조회 수에 따라 다르게 설정된다.
         * </p>
         *
         * @return {@code Sort} 객체로 변환된 정렬 기준.
         *         {@code LATEST}는 업로드 시점 내림차순으로 정렬되며,
         *         {@code LIKES}는 좋아요 수 내림차순으로 정렬하되 null 값은 마지막에 배치,
         *         {@code VIEWS}는 조회 수 내림차순으로 정렬된다.
         */
        private Sort toSort() {
            return switch (this) {
                case LATEST -> Sort.by(Sort.Order.desc("uploadedAt"));
                case LIKES -> Sort.by(Sort.Order.desc("likes"));
                case VIEWS -> Sort.by(Sort.Order.desc("views"));
            };
        }
    }
}
