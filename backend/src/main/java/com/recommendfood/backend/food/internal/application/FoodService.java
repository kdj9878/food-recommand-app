package com.recommendfood.backend.food.internal.application;

import static com.recommendfood.common.utils.TextUtils.isBlank;

import java.text.Normalizer;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.recommendfood.backend.food.FoodCatalog;
import com.recommendfood.backend.food.internal.records.FoodRecommendationSummary;
import com.recommendfood.backend.food.FoodSummary;
import com.recommendfood.backend.food.MukbangVideoSummary;
import com.recommendfood.backend.food.internal.repository.FoodRepository;
import com.recommendfood.backend.food.internal.repository.MukbangVideoRepository;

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

    private final FoodRepository foodRepository;
    private final MukbangVideoRepository mukbangVideoRepository;
    private final FoodSummaryMapper foodSummaryMapper;

    /**
     * 요청된 개수만큼 랜덤한 음식 추천 목록을 반환한다.
     * 추천 목록은 음식의 카테고리, 이름, 간단한 설명을 포함한다.
     *
     * @param limit 반환할 추천 음식의 최대 개수. 최소값은 1이며, 이 값이 0 이하인 경우 처리되지 않는다.
     *              최대값은 호출자 측에서 제약을 설정할 수 있다.
     * @return 요청된 개수만큼의 추천 음식 목록.
     *         반환된 각 음식 정보는 {@code FoodRecommendationSummary} 객체로 제공된다.
     */
    @Transactional(readOnly = true)
    public List<FoodRecommendationSummary> getRecommendedFoods(int limit) {
        List<FoodRecommendationSummary> foods = foodRepository.findRandomFoods(PageRequest.of(0, limit)).stream()
                .map(foodSummaryMapper::toRecommendationSummary)
                .toList();
        log.debug("추천 음식을 조회했습니다. limit={}, resultCount={}", limit, foods.size());
        return foods;
    }

    /**
     * 요청된 조건에 따라 랜덤한 음식 추천 목록을 반환하는 메서드.
     * <p>
     * 이 메서드는 특정 요리 유형 코드 또는 카테고리 코드 조건에 맞는 음식을 랜덤하게 검색하여 추천한다.
     * 조건이 없을 경우 기본적으로 {@code getRecommendedFoods(int limit)}를 호출하여
     * 요청된 개수만큼의 추천 음식 목록을 반환한다.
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
        PageRequest pageRequest = PageRequest.of(0, limit);
        boolean hasCuisineTypeCondition = cuisineTypeCodes != null && !cuisineTypeCodes.isEmpty();
        boolean hasCategoryCondition = categoryCodes != null && !categoryCodes.isEmpty();

        if (hasCuisineTypeCondition && hasCategoryCondition) {
            return foodRepository.findRandomFoodsByCuisineTypeInAndCategoryIn(cuisineTypeCodes, categoryCodes, pageRequest)
                    .stream()
                    .map(foodSummaryMapper::toRecommendationSummary)
                    .toList();
        }
        if (hasCuisineTypeCondition) {
            return foodRepository.findRandomFoodsByCuisineTypeIn(cuisineTypeCodes, pageRequest).stream()
                    .map(foodSummaryMapper::toRecommendationSummary)
                    .toList();
        }
        if (hasCategoryCondition) {
            return foodRepository.findRandomFoodsByCategoryIn(categoryCodes, pageRequest).stream()
                    .map(foodSummaryMapper::toRecommendationSummary)
                    .toList();
        }
        return getRecommendedFoods(limit);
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
     * 주어진 검색 조건에 따라 음식 목록을 조회하고 요약 정보를 반환하는 메서드.
     *
     * <p>이 메서드는 음식 이름, 요리 유형 코드, 카테고리 코드, 태그 조건에 따라 음식을 필터링하며,
     * 조건을 모두 충족하는 음식의 요약 정보를 최대 20개까지 반환한다. 조건이 주어지지 않을 경우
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
        String keyword = normalizeSearchCondition(query);
        List<String> normalizedCuisineTypeCodes = normalizeCodes(cuisineTypeCodes);
        List<String> normalizedCategoryCodes = normalizeCodes(categoryCodes);
        List<String> normalizedTagCodes = normalizeCodes(tagCodes);
        int cuisineTypeCount = normalizedCuisineTypeCodes.size();
        int categoryCount = normalizedCategoryCodes.size();
        int tagCount = normalizedTagCodes.size();
        List<String> queryCuisineTypeCodes = cuisineTypeCount == 0 ? List.of("__NO_CUISINE_TYPE_FILTER__") : normalizedCuisineTypeCodes;
        List<String> queryCategoryCodes = categoryCount == 0 ? List.of("__NO_CATEGORY_FILTER__") : normalizedCategoryCodes;
        List<String> queryTagCodes = tagCount == 0 ? List.of("__NO_TAG_FILTER__") : normalizedTagCodes;

        List<FoodRecommendationSummary> foods = foodRepository.searchFoods(
                        keyword,
                        queryCuisineTypeCodes,
                        cuisineTypeCount,
                        queryCategoryCodes,
                        categoryCount,
                        queryTagCodes,
                        tagCount,
                        PageRequest.of(0, 20)
                )
                .stream()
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

    private String normalizeSearchCondition(String value) {
        return value == null ? "" : value.trim();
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

    /**
     * 정규화된 검색어와 정확히 일치하는 음식 ID를 한 번의 카탈로그 조회로 반환한다.
     *
     * <p>입력과 DB 음식명 모두 Unicode NFKC, 공백 및 영문 대소문자를 동일하게
     * 정규화한다. 동일한 이름의 음식이 여러 개이면 가장 작은 음식 ID를 사용한다.</p>
     *
     * @param normalizedNames 정확히 일치시킬 정규화 음식명
     * @return 정규화 음식명별 음식 ID
     */
    @Override
    @Transactional(readOnly = true)
    public Map<String, Long> findFoodIdsByExactNames(Collection<String> normalizedNames) {
        Set<String> names = normalizedNames.stream()
                .filter(name -> name != null && !name.isBlank())
                .map(this::normalizeExactFoodName)
                .collect(Collectors.toSet());
        if (names.isEmpty()) {
            return Map.of();
        }

        return foodRepository.findAllByNormalizedNameIn(names).stream()
                .collect(Collectors.collectingAndThen(
                        Collectors.toMap(
                                food -> normalizeExactFoodName(food.getName()),
                                food -> food.getId(),
                                Math::min,
                                LinkedHashMap::new
                        ),
                        Map::copyOf
                ));
    }

    /**
     * 음식명을 검색 이력의 정규화 규칙과 같은 비교용 문자열로 변환한다.
     *
     * @param name 정규화할 음식명
     * @return NFKC와 공백 및 소문자 정규화를 적용한 음식명
     */
    private String normalizeExactFoodName(String name) {
        String normalized = Normalizer.normalize(name, Normalizer.Form.NFKC);
        return normalized.strip()
                .replaceAll("\\s+", " ")
                .toLowerCase(Locale.ROOT);
    }

    /**
     * 특정 음식 ID에 해당하는 먹방 비디오 목록을 조회하는 메서드.
     * <p>
     * 주어진 음식 ID를 기준으로 관련된 먹방 비디오를 찾아 반환한다.
     * 반환된 목록의 각 항목은 제목, 제작자, 업로드 경과 시간, 좋아요 수, 조회 수, 썸네일 URL, 비디오 URL 등의 정보를 포함한다.
     * </p>
     *
     * @param foodId 조회할 음식의 고유 ID. 해당 ID를 기반으로 먹방 비디오 목록을 검색한다.
     * @return {@code MukbangVideoSummary} 객체 리스트로 구성된 먹방 비디오 목록.
     *         관련된 비디오를 찾지 못한 경우 빈 리스트를 반환한다.
     */
    @Transactional(readOnly = true)
    public List<MukbangVideoSummary> getMukbangVideos(long foodId, String sort, int page, int size) {
        MukbangVideoSort videoSort = MukbangVideoSort.from(sort);
        if (MukbangVideoSort.isInvalid(sort)) {
            log.debug("먹방 동영상 정렬값이 유효하지 않아 기본값을 사용합니다. foodId={}, sort={}", foodId, sort);
        }
        PageRequest pageRequest = PageRequest.of(page, size, videoSort.toSort());
        List<MukbangVideoSummary> videos = mukbangVideoRepository.findByFood_Id(foodId, pageRequest).stream()
                .map(foodSummaryMapper::toMukbangVideoSummary)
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
         * @return 주어진 값에 해당하는 {@code MukbangVideoSort} 열거형 값.
         *         유효하지 않은 값의 경우 기본값 {@code LATEST}를 반환한다.
         */
        private static MukbangVideoSort from(String value) {
            if (isBlank(value)) {
                return LATEST;
            }

            try {
                return MukbangVideoSort.valueOf(value.toUpperCase());
            } catch (IllegalArgumentException ignored) {
                return LATEST;
            }
        }

        private static boolean isInvalid(String value) {
            if (isBlank(value)) {
                return false;
            }

            try {
                MukbangVideoSort.valueOf(value.toUpperCase());
                return false;
            } catch (IllegalArgumentException ignored) {
                return true;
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
