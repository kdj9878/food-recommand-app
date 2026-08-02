package com.recommendfood.batch.service;

import static com.recommendfood.common.utils.TextUtils.isBlank;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.recommendfood.batch.client.YoutubeMukbangClient;
import com.recommendfood.batch.client.YoutubeVideoMetadata;
import com.recommendfood.batch.config.MukbangCollectionProperties;
import com.recommendfood.batch.config.YoutubeQuotaTracker;
import com.recommendfood.batch.entity.FoodCollectionCursor;
import com.recommendfood.batch.entity.MukbangSearchResult;
import com.recommendfood.batch.repository.FoodCollectionCursorRepository;
import com.recommendfood.batch.repository.FoodRepository;
import com.recommendfood.batch.repository.MukbangSearchResultRepository;
import com.recommendfood.batch.repository.MukbangVideoRepository;
import com.recommendfood.common.domain.Food;
import com.recommendfood.common.domain.FoodAiRecipeIngredient;
import com.recommendfood.common.domain.MukbangVideo;

import lombok.RequiredArgsConstructor;

/**
 * 음식 시드를 순회하며 YouTube 먹방 동영상과 AI 레시피 정보를 수집한다.
 *
 * <p>요리 유형별 커서를 이용해 수집 대상을 순환하고, 실행별 API 할당량 안에서 검색 결과와
 * 동영상 메타데이터를 저장한다. 전체 수집 작업은 하나의 트랜잭션으로 처리된다.</p>
 */
@Service
@RequiredArgsConstructor
public class MukbangCollectionService {

    private static final Logger log = LoggerFactory.getLogger(MukbangCollectionService.class);

    /**
     * 유튜브 비디오 검색 결과를 처리할 때 한 번에 요청하는 비디오 ID의 최대 개수를 나타내는 상수.
     *
     * <p>이 값은 유튜브 API 호출 시 ID 리스트를 나누어 요청하거나, 대량의 비디오 데이터를 처리할 때
     * 작업 단위를 정의하는 기준으로 사용된다. 해당 배치 크기를 초과하는 요청 또는 데이터 처리는
     * 분할(chunking)되어 수행된다.</p>
     *
     * <p>현재 값: 50</p>
     *
     * <p>유효 범위: 1 이상, 유튜브 API의 Batch Request 제한보다 작거나 같아야 함.</p>
     */
    private static final int YOUTUBE_VIDEOS_LIST_BATCH_SIZE = 50;

    private final MukbangCollectionProperties properties;
    private final YoutubeMukbangClient youtubeClient;
    private final FoodRepository foodRepository;
    private final MukbangVideoRepository mukbangVideoRepository;
    private final MukbangSearchResultRepository searchResultRepository;
    private final FoodCollectionCursorRepository cursorRepository;
    private final ObjectMapper objectMapper;

    /**
     * 먹방 관련 비디오 데이터를 수집하는 메서드.
     *
     * <p>이 메서드는 설정 유효성을 검증하고, 음식 데이터를 로드하여 각 데이터를 기반으로
     * 유튜브 검색을 수행한다. 검색된 결과를 기반으로 비디오 메타데이터를 조회하며,
     * 조회한 데이터를 데이터베이스에 갱신 및 저장한다. 처리 중 유튜브 API 쿼터가 초과될 경우
     * 해당 작업을 제한한다.</p>
     *
     * @return {@code MukbangCollectionResult} 객체로,
     *         - 선택된 음식 개수
     *         - 처리된 비디오 개수
     *         - 사용된 유튜브 API 쿼터 유닛 수를 포함한다.
     */
    @Transactional
    public MukbangCollectionResult collect() {
        validateConfiguration();

        YoutubeQuotaTracker quotaTracker = new YoutubeQuotaTracker(properties.quotaLimitUnits());
        Map<FoodRecipeSeedKey, AiRecipeSeed> recipesByFood = loadFoodRecipeSeeds();
        List<FoodSeed> selectedFoods = selectFoods(loadFoodSeeds(), recipesByFood);
        List<FoodSeed> processedFoods = new ArrayList<>();
        List<SearchSelection> selections = new ArrayList<>();

        for (FoodSeed food : selectedFoods) {
            log.info("할당량을 확인합니다: {}", quotaTracker.usedUnits());
            if (!quotaTracker.canSpend(YoutubeQuotaTracker.SEARCH_LIST_COST)) {
                log.info("할당량 한도를 초과하여 음식 수집을 중단합니다: {}", food.name());
                break;
            }

            log.info("음식의 동영상을 수집합니다: {} ({}/{})", food.name(), food.cuisineType(), food.category());
            String query = properties.queryTemplate().replace("{food}", food.name())
                    .replace("{category}", food.category());
            List<String> searchedVideoIds = youtubeClient.searchVideoIds(
                    properties.youtubeApiKey(),
                    query,
                    properties.videosPerFood()
            );
            quotaTracker.spend(YoutubeQuotaTracker.SEARCH_LIST_COST);

            List<String> mergedVideoIds = mergeSearchResults(food, query, searchedVideoIds);
            selections.add(new SearchSelection(food, query, mergedVideoIds));
            processedFoods.add(food);
        }

        Set<String> selectedVideoIds = new LinkedHashSet<>();
        for (SearchSelection selection : selections) {
            selectedVideoIds.addAll(selection.videoIds());
        }

        Map<String, YoutubeVideoMetadata> metadataById = new LinkedHashMap<>();
        for (List<String> batch : chunk(new ArrayList<>(selectedVideoIds))) {
            if (!quotaTracker.canSpend(YoutubeQuotaTracker.VIDEOS_LIST_COST)) {
                break;
            }

            metadataById.putAll(youtubeClient.fetchMetadata(properties.youtubeApiKey(), batch));
            quotaTracker.spend(YoutubeQuotaTracker.VIDEOS_LIST_COST);
        }

        int upsertedVideos = upsertVideos(selections, metadataById);
        moveCursors(processedFoods);

        return new MukbangCollectionResult(processedFoods.size(), upsertedVideos, quotaTracker.usedUnits());
    }

    /**
     * 먹방 수집 배치 프로세스를 실행하기 전에 설정값을 검증하는 메서드.
     *
     * <p>다음 조건을 기반으로 설정값의 유효성을 검증한다:
     * <ul>
     *     <li>유튜브 API 키가 설정되었는지 확인. 설정되지 않았을 경우 예외 발생.</li>
     *     <li>쿼터 제한 단위(quota-limit-units)가 4000을 초과하지 않도록 확인. 초과 시 예외 발생.</li>
     *     <li>음식당 비디오 개수(videos-per-food)가 1 이상 50 이하인지 확인. 범위 외로 벗어날 경우 예외 발생.</li>
     *     <li>카테고리당 음식 개수(food-limit-per-category)가 1 이상인지 확인. 1 미만일 경우 예외 발생.</li>
     * </ul>
     *
     * <p>이 메서드는 설정에 대한 기본적인 유효성을 보장하며, 배치 작업이 중단되지 않고
     * 안정적으로 실행되도록 돕는다.</p>
     *
     * @throws IllegalStateException 설정값이 유효하지 않은 경우 발생.
     */
    private void validateConfiguration() {
        if (isBlank(properties.youtubeApiKey())) {
            throw new IllegalStateException("YOUTUBE_API_KEY is required for mukbang collection batch.");
        }
        if (properties.quotaLimitUnits() > 4000) {
            log.error("mukbang.collection.quota-limit-units는 4000을 초과할 수 없습니다. 설정값={}", properties.quotaLimitUnits());
            throw new IllegalStateException("mukbang.collection.quota-limit-units must not exceed 4000.");
        }
        if (properties.videosPerFood() < 1 || properties.videosPerFood() > 50) {
            log.error("mukbang.collection.videos-per-food는 1에서 50 사이여야 합니다. 설정값={}", properties.videosPerFood());
            log.error("mukbang.collection.food-limit-per-category는 1 이상이어야 합니다. 설정값={}", properties.foodLimitPerCategory());
            throw new IllegalStateException("mukbang.collection.videos-per-food must be between 1 and 50.");
        }
        if (properties.foodLimitPerCategory() < 1) {
            log.error("mukbang.collection.food-limit-per-category는 1 이상이어야 합니다. 설정값={}", properties.foodLimitPerCategory());
            throw new IllegalStateException("mukbang.collection.food-limit-per-category must be at least 1.");
        }
    }

    /**
     * 음식 시드 데이터를 로드하는 메서드.
     *
     * <p>음식 시드 파일 경로를 확인하고, 해당 파일을 읽어 {@link FoodSeedCuisineType} 리스트로 변환한다.
     * 파일이 존재하지 않거나 읽기에 실패할 경우, 예외를 발생시킨다.</p>
     *
     * @return 음식 시드 데이터의 {@link FoodSeedCuisineType} 리스트.
     *         각 {@code FoodSeedCuisineType}는 요리 유형과 해당 요리 유형에 속하는 음식의 목록을 포함한다.
     */
    private List<FoodSeedCuisineType> loadFoodSeeds() {
        Path seedPath = resolveSeedPath();
        try {
            return objectMapper.readValue(
                    Files.readString(seedPath),
                    new TypeReference<List<FoodSeedCuisineType>>() {
                    }
            );
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to read food seed file: " + seedPath, exception);
        }
    }

    /**
     * 음식 레시피 시드 데이터를 로드하는 메서드.
     *
     * <p>다음 작업을 수행한다:
     * <ul>
     *   <li>설정 파일 경로가 유효한지 확인. 유효하지 않을 경우 예외를 발생시킨다.</li>
     *   <li>파일의 존재 여부를 확인. 파일이 없을 경우 예외를 발생시킨다.</li>
     *   <li>레시피 시드 파일의 내용을 읽어 {@link FoodRecipeSeed} 객체 리스트로 변환한다.</li>
     *   <li>요리 유형, 카테고리, 음식명을 기준으로 키를 생성하여 {@link AiRecipeSeed} 객체를 매핑한 맵을 생성한다.</li>
     * </ul>
     *
     * <p>파일 읽기나 변환 작업 중 문제가 발생할 경우 {@link IllegalStateException}를 발생시킨다.
     *
     * @return 음식 레시피 시드 데이터를 {@link FoodRecipeSeedKey}와 {@link AiRecipeSeed}의 맵으로 반환.
     *         키는 레시피 시드의 요리 유형, 카테고리, 이름 조합이며, 값은 연결된 레시피 데이터이다.
     */
    private Map<FoodRecipeSeedKey, AiRecipeSeed> loadFoodRecipeSeeds() {
        if (isBlank(properties.recipeSeedFile())) {
            throw new IllegalStateException("Recipe seed file is not configured.");
        }
        Path seedPath = Path.of(properties.recipeSeedFile());
        if (!Files.exists(seedPath)) {
            throw new IllegalStateException("Recipe seed file does not exist: " + seedPath);
        }
        try {
            List<FoodRecipeSeed> recipeSeeds = objectMapper.readValue(
                    Files.readString(seedPath),
                    new TypeReference<List<FoodRecipeSeed>>() {
                    }
            );
            Map<FoodRecipeSeedKey, AiRecipeSeed> recipesByFood = new LinkedHashMap<>();
            for (FoodRecipeSeed recipeSeed : recipeSeeds) {
                recipesByFood.put(
                        new FoodRecipeSeedKey(recipeSeed.cuisineType(), recipeSeed.category(), recipeSeed.name()),
                        recipeSeed.aiRecipe()
                );
            }
            return recipesByFood;
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to read food recipe seed file: " + seedPath, exception);
        }
    }

    /**
     * 음식 시드 파일의 경로를 확인하고 반환하는 메서드.
     *
     * <p>이 메서드는 설정된 음식 시드 파일 경로를 기반으로 해당 파일의 존재 여부를 검증한다.
     * 파일이 존재하지 않는 경우 예외를 발생시킨다.</p>
     *
     * @return 유효한 음식 시드 파일 경로. {@link Path} 객체로 반환되며, 파일이 반드시 존재한다는 점이 보장된다.
     * @throws IllegalStateException 설정된 음식 시드 파일이 존재하지 않을 경우 발생.
     */
    private Path resolveSeedPath() {
        Path configuredPath = Path.of(properties.seedFile());
        if (Files.exists(configuredPath)) {
            return configuredPath;
        }
        throw new IllegalStateException("Food seed file does not exist: " + properties.seedFile());
    }

    /**
     * 주어진 요리 유형 목록과 음식 레시피 맵을 기반으로 음식을 선택하는 메서드.
     *
     * <p>이 메서드는 각 요리 유형별로 특정 개수의 음식을 선택하여 {@link FoodSeed} 객체를 생성하고,
     * 반환 리스트에 추가한다. 요리 유형의 커서는 저장소에서 조회되며, 저장된 커서를 기준으로 시작 위치가 결정된다.
     * 선택된 음식은 연결된 레시피 데이터와 함께 {@link FoodSeed}로 매핑된다.</p>
     *
     * @param cuisineTypes    음식을 선택할 기준이 되는 요리 유형 리스트. 각 {@link FoodSeedCuisineType} 객체는
     *                        요리 유형 정보와 음식 아이템 리스트를 포함한다.
     * @param recipesByFood    각 음식에 대한 레시피 데이터 맵. 키는 {@link FoodRecipeSeedKey}이며,
     *                        값은 {@link AiRecipeSeed} 객체이다. 레시피 데이터가 없는 음식은
     *                        {@code null}을 레시피로 설정한다.
     * @return 선택된 음식의 리스트. 각 음식은 {@link FoodSeed} 객체로 포함되며, 음식명 및 카테고리 정보와
     *         연결된 레시피 데이터를 포함한다.
     */
    private List<FoodSeed> selectFoods(List<FoodSeedCuisineType> cuisineTypes, Map<FoodRecipeSeedKey, AiRecipeSeed> recipesByFood) {
        List<FoodSeed> selectedFoods = new ArrayList<>();
        for (FoodSeedCuisineType cuisineType : cuisineTypes) {
            if (cuisineType.foods() == null || cuisineType.foods().isEmpty()) {
                continue;
            }

            FoodCollectionCursor cursor = cursorRepository.findByCuisineType(cuisineType.cuisineType())
                    .orElseGet(() -> cursorRepository.save(FoodCollectionCursor.create(cuisineType.cuisineType())));
            int startIndex = cursor.getNextIndex() % cuisineType.foods().size();
            int limit = Math.min(properties.foodLimitPerCategory(), cuisineType.foods().size());

            for (int offset = 0; offset < limit; offset++) {
                FoodSeedItem food = cuisineType.foods().get((startIndex + offset) % cuisineType.foods().size());
                selectedFoods.add(new FoodSeed(
                        cuisineType.cuisineType(),
                        food.category(),
                        food.name(),
                        food.englishName(),
                        food.shortDescription(),
                        food.description(),
                        food.tags(),
                        recipesByFood.get(new FoodRecipeSeedKey(cuisineType.cuisineType(), food.category(), food.name()))
                ));
            }
        }
        return selectedFoods;
    }

    /**
     * 검색된 비디오 ID 목록을 기존 결과와 합치고, 병합된 결과를 데이터베이스에 저장하는 메서드.
     *
     * <p>해당 메서드는 주어진 음식, 검색어, 조회 결과 비디오 ID 목록을 기반으로
     * 중복되지 않은 비디오 ID 목록을 생성한 후, 각 비디오 ID에 대한 순서를 업데이트하거나
     * 새로 생성하여 저장한다.</p>
     *
     * @param food           검색의 기준이 되는 음식 정보. {@code FoodSeed} 객체로, 카테고리와 이름을 포함함.
     * @param query          검색에 사용된 검색어 문자열.
     * @param searchedVideoIds 외부 API를 통해 검색된 비디오 ID들의 리스트.
     */
    private List<String> mergeSearchResults(FoodSeed food, String query, List<String> searchedVideoIds) {
        List<MukbangSearchResult> previousResults = searchResultRepository
                .findByCuisineTypeAndFoodNameAndQueryOrderByResultOrderAsc(food.cuisineTypeDbCode(), food.name(), query);
        LinkedHashSet<String> mergedVideoIds = new LinkedHashSet<>(searchedVideoIds);
        previousResults.stream()
                .map(MukbangSearchResult::getVideoId)
                .forEach(mergedVideoIds::add);

        int order = 0;
        for (String videoId : mergedVideoIds) {
            int resultOrder = order++;
            MukbangSearchResult result = searchResultRepository
                    .findByCuisineTypeAndFoodNameAndQueryAndVideoId(food.cuisineTypeDbCode(), food.name(), query, videoId)
                    .orElseGet(() -> MukbangSearchResult.create(
                            food.cuisineTypeDbCode(),
                            food.name(),
                            query,
                            videoId,
                            resultOrder
                    ));
            result.updateOrder(resultOrder);
            searchResultRepository.save(result);
        }

        return new ArrayList<>(mergedVideoIds);
    }

    /**
     * 주어진 음식 선택 목록과 비디오 메타데이터 맵을 기반으로 먹방 비디오 데이터를 갱신 또는 삽입하는 메서드.
     *
     * <p>이 메서드는 다음과 같은 작업을 수행한다:
     * <ul>
     *   <li>음식 정보를 데이터베이스에서 조회하고 존재하지 않으면 생성.</li>
     *   <li>각 음식에 대한 AI 레시피 데이터를 갱신.</li>
     *   <li>비디오 ID와 메타데이터를 기반으로 비디오 데이터를 갱신 또는 삽입.</li>
     * </ul>
     * <p>데이터베이스에 갱신되거나 삽입된 비디오 데이터의 총 개수를 반환한다.</p>
     *
     * @param selections 처리할 음식 선택 정보 리스트. 각 {@code SearchSelection} 객체는 선정된 음식 정보와 비디오 ID 목록을 포함한다.
     * @param metadataById 비디오 메타데이터를 비디오 ID를 키로 사용하는 맵. 비디오의 제목, 제작자, 업로드 날짜 등 상세 정보를 포함한다.
     * @return 데이터베이스에 갱신 또는 삽입된 비디오 데이터의 총 개수.
     */
    private int upsertVideos(List<SearchSelection> selections, Map<String, YoutubeVideoMetadata> metadataById) {
        int upserted = 0;
        Instant collectedAt = Instant.now();

        for (SearchSelection selection : selections) {
            Food food = foodRepository
                    .findByCuisineTypeAndCategoryAndName(
                            selection.food().cuisineTypeDbCode(),
                            selection.food().categoryDbCode(),
                            selection.food().name()
                    )
                    .map(existingFood -> {
                        existingFood.updateSeedData(
                                selection.food().englishName(),
                                selection.food().cuisineType(),
                                selection.food().shortDescription(),
                                selection.food().description(),
                                selection.food().tags()
                        );
                        return existingFood;
                    })
                    .orElseGet(() -> foodRepository.save(Food.create(
                            selection.food().name(),
                            selection.food().englishName(),
                            selection.food().cuisineType(),
                            selection.food().category(),
                            selection.food().shortDescription(),
                            selection.food().description(),
                            selection.food().tags()
                    )));

            updateAiRecipe(food, selection.food().aiRecipe());

            for (String videoId : selection.videoIds()) {
                YoutubeVideoMetadata metadata = metadataById.get(videoId);
                if (metadata == null) {
                    continue;
                }

                MukbangVideo video = mukbangVideoRepository.findByFoodAndVideoId(food, videoId)
                        .orElseGet(() -> MukbangVideo.create(food, videoId));
                video.updateMetadata(
                        metadata.title(),
                        metadata.creator(),
                        metadata.uploadedAt(),
                        metadata.likes(),
                        metadata.views(),
                        metadata.thumbnailUrl(),
                        metadata.youtubeUrl(),
                        collectedAt
                );
                mukbangVideoRepository.save(video);
                upserted++;
            }
        }

        return upserted;
    }

    /**
     * 음식 객체에 AI 레시피 데이터를 갱신하는 메서드.
     *
     * <p>이 메서드는 주어진 {@link AiRecipeSeed} 객체를 기반으로 음식 객체의 레시피 데이터를 업데이트한다.
     * {@code recipe}가 {@code null}인 경우 작업을 중지한다.
     * 레시피의 요약, 인분, 조리 시간, 난이도, 출처 유형, 재료 및 조리 과정을 포함한 정보를 갱신한다.
     * 재료 리스트는 AI 레시피에서 {@link FoodAiRecipeIngredient} 객체로 매핑 후
     * {@code food} 객체에 설정된다.
     * </p>
     *
     * @param food   레시피 데이터를 갱신할 음식 객체. {@link Food} 객체로, 갱신 대상 데이터를 포함한다.
     * @param recipe 음식 레시피 시드 데이터. {@link AiRecipeSeed} 객체로, 갱신할 레시피 정보를 포함하며
     *               {@code null}일 경우 작업이 중단된다.
     */
    private void updateAiRecipe(Food food, AiRecipeSeed recipe) {
        if (recipe == null) {
            return;
        }
        food.updateAiRecipe(
                recipe.summary(),
                recipe.serving(),
                recipe.cookingTimeMinutes(),
                recipe.difficulty(),
                recipe.sourceType(),
                recipe.ingredients().stream()
                        .map(ingredient -> FoodAiRecipeIngredient.create(ingredient.name(), ingredient.amount()))
                        .toList(),
                recipe.steps()
        );
    }

    /**
     * 주어진 음식 시드 목록을 기반으로 각 요리 유형의 커서를 이동시키는 메서드.
     *
     * <p>선택된 음식 목록에서 각 요리 유형별로 선택된 음식의 개수를 계산하고,
     * 해당 요리 유형의 커서를 찾아 이동시킨다. 만약 요리 유형에 해당하는 커서가
     * 존재하지 않을 경우 새로 생성한다.</p>
     *
     * @param selectedFoods 선택된 음식 시드 목록. 각 {@link FoodSeed}는 음식의 요리 유형, 카테고리와 이름을 포함한다.
     */
    private void moveCursors(List<FoodSeed> selectedFoods) {
        Map<String, Integer> selectedCountByCuisineType = new LinkedHashMap<>();
        for (FoodSeed food : selectedFoods) {
            selectedCountByCuisineType.merge(food.cuisineTypeDbCode(), 1, Integer::sum);
        }

        for (Map.Entry<String, Integer> entry : selectedCountByCuisineType.entrySet()) {
            FoodCollectionCursor cursor = cursorRepository.findByCuisineType(entry.getKey())
                    .orElseGet(() -> cursorRepository.save(FoodCollectionCursor.create(entry.getKey())));
            cursor.moveTo(cursor.getNextIndex() + entry.getValue());
        }
    }

    /**
     * 주어진 리스트를 일정한 크기로 나누어 여러 개의 하위 리스트로 분할하는 메서드.
     *
     * <p>이 메서드는 {@code MukbangCollectionService.YOUTUBE_VIDEOS_LIST_BATCH_SIZE} 값을 기준으로
     * 입력 리스트를 순차적으로 자르고, 각 부분 리스트를 새로운 리스트에 추가하여 반환한다.
     * 만약 리스트의 크기가 배치 크기보다 작거나 나머지가 있을 경우, 마지막 하위 리스트에 나머지 요소가 포함된다.</p>
     *
     * @param <T> 리스트 항목의 타입.
     * @param items 분할 대상이 되는 입력 리스트.
     *              {@code null}일 경우 작업이 수행되지 않으며 빈 리스트가 반환된다.
     *
     * @return 분할된 하위 리스트들을 포함하는 리스트.
     *         각 하위 리스트의 크기는 {@code MukbangCollectionService.YOUTUBE_VIDEOS_LIST_BATCH_SIZE}를 초과하지 않는다.
     */
    private static <T> List<List<T>> chunk(List<T> items) {
        List<List<T>> chunks = new ArrayList<>();
        for (int start = 0; start < items.size(); start += YOUTUBE_VIDEOS_LIST_BATCH_SIZE) {
            chunks.add(items.subList(start, Math.min(start + YOUTUBE_VIDEOS_LIST_BATCH_SIZE, items.size())));
        }
        return chunks;
    }

    private record FoodSeedCuisineType(String cuisineType, List<FoodSeedItem> foods) {
    }

    private record FoodSeedItem(
            String name,
            String englishName,
            String category,
            String shortDescription,
            String description,
            List<String> tags
    ) {
    }

    private record FoodSeed(
            String cuisineType,
            String category,
            String name,
            String englishName,
            String shortDescription,
            String description,
            List<String> tags,
            AiRecipeSeed aiRecipe
    ) {

        private String cuisineTypeDbCode() {
            return cuisineType;
        }

        private String categoryDbCode() {
            return category;
        }
    }

    private record AiRecipeSeed(
            String summary,
            String serving,
            int cookingTimeMinutes,
            String difficulty,
            String sourceType,
            List<AiRecipeIngredientSeed> ingredients,
            List<String> steps
    ) {
    }

    private record AiRecipeIngredientSeed(String name, String amount) {
    }

    private record FoodRecipeSeed(
            String cuisineType,
            String category,
            String name,
            AiRecipeSeed aiRecipe
    ) {
    }

    private record FoodRecipeSeedKey(String cuisineType, String category, String name) {
    }

    private record SearchSelection(FoodSeed food, String query, List<String> videoIds) {
    }
}
