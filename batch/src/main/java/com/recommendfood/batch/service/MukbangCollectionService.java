package com.recommendfood.batch.service;

import static com.recommendfood.common.utils.TextUtils.isBlank;

import java.time.Clock;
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
import com.recommendfood.common.domain.MukbangVideo;

import org.springframework.beans.factory.annotation.Autowired;

/**
 * DB에 등록된 음식을 순회하며 YouTube 먹방 동영상을 수집한다.
 *
 * <p>요리 유형별 커서를 이용해 수집 대상을 순환하고, 실행별 API 할당량 안에서 검색 결과와
 * 동영상 메타데이터를 저장한다. 전체 DB 변경은 하나의 트랜잭션으로 처리되지만 이미 수행한
 * YouTube API 호출과 사용한 할당량은 롤백되지 않는다.</p>
 */
@Service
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
    private final Clock clock;

    @Autowired
    public MukbangCollectionService(
            MukbangCollectionProperties properties, YoutubeMukbangClient youtubeClient,
            FoodRepository foodRepository, MukbangVideoRepository mukbangVideoRepository,
            MukbangSearchResultRepository searchResultRepository, FoodCollectionCursorRepository cursorRepository
    ) {
        this(properties, youtubeClient, foodRepository, mukbangVideoRepository,
                searchResultRepository, cursorRepository, Clock.systemUTC());
    }

    MukbangCollectionService(
            MukbangCollectionProperties properties, YoutubeMukbangClient youtubeClient,
            FoodRepository foodRepository, MukbangVideoRepository mukbangVideoRepository,
            MukbangSearchResultRepository searchResultRepository, FoodCollectionCursorRepository cursorRepository,
            Clock clock
    ) {
        this.properties = properties;
        this.youtubeClient = youtubeClient;
        this.foodRepository = foodRepository;
        this.mukbangVideoRepository = mukbangVideoRepository;
        this.searchResultRepository = searchResultRepository;
        this.cursorRepository = cursorRepository;
        this.clock = clock;
    }

    /**
     * DB에서 선택한 음식의 먹방 영상을 수집·저장한다. 음식 기본 정보와 레시피는 변경하지 않는다.
     *
     * <p>이 메서드는 설정 유효성을 검증하고, 음식 데이터를 로드하여 각 데이터를 기반으로
     * 유튜브 검색을 수행한다. 검색된 결과를 기반으로 비디오 메타데이터를 조회하며,
     * 조회한 데이터를 데이터베이스에 갱신 및 저장한다. 처리 중 유튜브 API 쿼터가 초과될 경우
     * 해당 작업을 제한한다.</p>
     *
     * @return 검색까지 완료한 음식 수, 저장한 영상 수와 사용한 YouTube API 할당량
     * @throws IllegalStateException 설정값이 유효하지 않은 경우
     */
    @Transactional
    public MukbangCollectionResult collect() {
        validateConfiguration();

        YoutubeQuotaTracker quotaTracker = new YoutubeQuotaTracker(properties.quotaLimitUnits());
        List<Food> selectedFoods = selectFoods();
        BatchProcessingRecorder.observe(Map.of("selectedFoods", (long) selectedFoods.size()));
        List<Food> processedFoods = new ArrayList<>();
        List<Food> cursorAdvancedFoods = new ArrayList<>();
        List<SearchSelection> selections = new ArrayList<>();

        for (Food food : selectedFoods) {
            log.debug("먹방 수집 할당량 확인. food={}, usedQuotaUnits={}", food.getName(), quotaTracker.usedUnits());
            if (!quotaTracker.canSpend(YoutubeQuotaTracker.SEARCH_LIST_COST)) {
                // 다음 검색 호출에 필요한 할당량 부족으로 안전한 조기 종료
                log.warn(
                        "YouTube 할당량 부족으로 먹방 수집을 중단합니다. food={}, processedFoods={}, usedQuotaUnits={}, quotaLimitUnits={}",
                        food.getName(), processedFoods.size(), quotaTracker.usedUnits(), properties.quotaLimitUnits()
                );
                break;
            }

            log.debug(
                    "음식별 먹방 동영상 수집 시작. food={}, cuisineType={}, category={}",
                    food.getName(), food.getCuisineType(), food.getCategory()
            );
            String query = properties.queryTemplate().replace("{food}", food.getName())
                    .replace("{category}", food.getCategory());
            List<String> searchedVideoIds = youtubeClient.searchVideoIds(
                    properties.youtubeApiKey(),
                    query,
                    properties.videosPerFood()
            );
            quotaTracker.spend(YoutubeQuotaTracker.SEARCH_LIST_COST);

            List<String> mergedVideoIds = mergeSearchResults(food, query, searchedVideoIds);
            selections.add(new SearchSelection(food, query, mergedVideoIds, Set.copyOf(searchedVideoIds), clock.instant()));
            processedFoods.add(food);
            cursorAdvancedFoods.add(food);
        }

        Set<String> selectedVideoIds = new LinkedHashSet<>();
        for (SearchSelection selection : selections) {
            selectedVideoIds.addAll(selection.videoIds());
        }

        Map<String, YoutubeVideoMetadata> metadataById = new LinkedHashMap<>();
        Set<String> queriedVideoIds = new LinkedHashSet<>();
        for (List<String> batch : chunk(new ArrayList<>(selectedVideoIds))) {
            if (!quotaTracker.canSpend(YoutubeQuotaTracker.VIDEOS_LIST_COST)) {
                break;
            }

            metadataById.putAll(youtubeClient.fetchMetadata(properties.youtubeApiKey(), batch));
            queriedVideoIds.addAll(batch);
            quotaTracker.spend(YoutubeQuotaTracker.VIDEOS_LIST_COST);
        }

        int upsertedVideos = upsertVideos(selections, metadataById, queriedVideoIds);
        moveCursors(cursorAdvancedFoods);

        BatchProcessingRecorder.add(Map.of("processedFoods", (long) processedFoods.size(),
                "upsertedVideos", (long) upsertedVideos));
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
     * DB의 요리 유형·ID 순서로 음식을 선택한다. 기존 인덱스 커서는 그대로 재사용한다.
     *
     * @return 요리 유형별 제한 개수 내에서 순환 선택한 음식
     */
    private List<Food> selectFoods() {
        Map<String, List<Food>> foodsByCuisineType = new LinkedHashMap<>();
        for (Food food : foodRepository.findAllByOrderByCuisineTypeAscIdAsc()) {
            foodsByCuisineType.computeIfAbsent(food.getCuisineType(), key -> new ArrayList<>()).add(food);
        }
        List<Food> selectedFoods = new ArrayList<>();
        for (var entry : foodsByCuisineType.entrySet()) {
            FoodCollectionCursor cursor = cursorRepository.findByCuisineType(entry.getKey())
                    .orElseGet(() -> cursorRepository.save(FoodCollectionCursor.create(entry.getKey())));
            List<Food> foods = entry.getValue();
            int startIndex = Math.floorMod(cursor.getNextIndex(), foods.size());
            int limit = Math.min(properties.foodLimitPerCategory(), foods.size());
            for (int offset = 0; offset < limit; offset++) {
                selectedFoods.add(foods.get((startIndex + offset) % foods.size()));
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
     * @param food           검색의 기준이 되는 음식 정보. {@code Food} 객체로, 카테고리와 이름을 포함함.
     * @param query          검색에 사용된 검색어 문자열.
     * @param searchedVideoIds 외부 API를 통해 검색된 비디오 ID들의 리스트.
     * @return 새 검색 결과를 우선하고 기존 결과를 뒤에 합친 중복 없는 영상 ID 목록
     */
    private List<String> mergeSearchResults(Food food, String query, List<String> searchedVideoIds) {
        List<MukbangSearchResult> previousResults = searchResultRepository
                .findByCuisineTypeAndFoodNameAndQueryOrderByResultOrderAsc(food.getCuisineType(), food.getName(), query);
        LinkedHashSet<String> mergedVideoIds = new LinkedHashSet<>(searchedVideoIds);
        previousResults.stream()
                .map(MukbangSearchResult::getVideoId)
                .forEach(mergedVideoIds::add);

        int order = 0;
        for (String videoId : mergedVideoIds) {
            int resultOrder = order++;
            MukbangSearchResult result = searchResultRepository
                    .findByCuisineTypeAndFoodNameAndQueryAndVideoId(food.getCuisineType(), food.getName(), query, videoId)
                    .orElseGet(() -> MukbangSearchResult.create(
                            food.getCuisineType(),
                            food.getName(),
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
     *   <li>선택한 DB 음식에 영상 연결.</li>
     *   <li>비디오 ID와 메타데이터를 기반으로 비디오 데이터를 갱신 또는 삽입.</li>
     * </ul>
     * <p>데이터베이스에 갱신되거나 삽입된 비디오 데이터의 총 개수를 반환한다.</p>
     *
     * @param selections 처리할 음식 선택 정보 리스트. 각 {@code SearchSelection} 객체는 선정된 음식 정보와 비디오 ID 목록을 포함한다.
     * @param metadataById 비디오 메타데이터를 비디오 ID를 키로 사용하는 맵. 비디오의 제목, 제작자, 업로드 날짜 등 상세 정보를 포함한다.
     * @return 데이터베이스에 갱신 또는 삽입된 비디오 데이터의 총 개수.
     */
    private int upsertVideos(List<SearchSelection> selections, Map<String, YoutubeVideoMetadata> metadataById,
                             Set<String> queriedVideoIds) {
        int upserted = 0;
        Instant collectedAt = clock.instant();

        for (SearchSelection selection : selections) {
            Food food = selection.food();

            for (String videoId : selection.videoIds()) {
                YoutubeVideoMetadata metadata = metadataById.get(videoId);
                if (metadata == null) {
                    if (queriedVideoIds.contains(videoId)) {
                        mukbangVideoRepository.findByFoodAndVideoId(food, videoId).ifPresent(video ->
                                video.updateAgeRestriction(com.recommendfood.common.domain.YoutubeAgeRestriction.UNKNOWN,
                                        collectedAt));
                    }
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
                video.updateAgeRestriction(metadata.ageRestriction(), collectedAt);
                if (selection.strictMatches().contains(videoId)) {
                    video.recordStrictSearchMatch(selection.query(), selection.matchedAt());
                }
                mukbangVideoRepository.save(video);
                upserted++;
            }
        }

        return upserted;
    }

    /**
     * 주어진 음식 목록을 기반으로 각 요리 유형의 커서를 이동시키는 메서드.
     *
     * <p>선택된 음식 목록에서 각 요리 유형별로 선택된 음식의 개수를 계산하고,
     * 해당 요리 유형의 커서를 찾아 이동시킨다. 만약 요리 유형에 해당하는 커서가
     * 존재하지 않을 경우 새로 생성한다.</p>
     *
     * @param selectedFoods 선택된 음식 목록. 각 {@link Food}는 음식의 요리 유형, 카테고리와 이름을 포함한다.
     */
    private void moveCursors(List<Food> selectedFoods) {
        Map<String, Integer> selectedCountByCuisineType = new LinkedHashMap<>();
        for (Food food : selectedFoods) {
            selectedCountByCuisineType.merge(food.getCuisineType(), 1, Integer::sum);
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
     * @param items 분할 대상인 null이 아닌 입력 리스트
     *
     * @return 분할된 하위 리스트들을 포함하는 리스트.
     *         각 하위 리스트의 크기는 {@code MukbangCollectionService.YOUTUBE_VIDEOS_LIST_BATCH_SIZE}를 초과하지 않는다.
     * @throws NullPointerException {@code items}가 null인 경우
     */
    private static <T> List<List<T>> chunk(List<T> items) {
        List<List<T>> chunks = new ArrayList<>();
        for (int start = 0; start < items.size(); start += YOUTUBE_VIDEOS_LIST_BATCH_SIZE) {
            chunks.add(items.subList(start, Math.min(start + YOUTUBE_VIDEOS_LIST_BATCH_SIZE, items.size())));
        }
        return chunks;
    }

    /**
     * 검색을 완료한 음식과 저장 순서를 유지하는 영상 ID 목록.
     *
     * @param food 검색 대상 음식
     * @param query YouTube 검색어
     * @param videoIds 새 결과와 기존 결과를 병합한 영상 ID 목록
     * @param strictMatches 이번 strict 검색 응답에 실제 포함된 ID. 기존 병합 결과와 구분
     * @param matchedAt strict 검색 완료 시각
     */
    private record SearchSelection(Food food, String query, List<String> videoIds,
                                   Set<String> strictMatches, Instant matchedAt) {
    }
}
