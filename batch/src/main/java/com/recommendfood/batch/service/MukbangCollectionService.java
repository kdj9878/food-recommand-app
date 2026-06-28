package com.recommendfood.batch.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.recommendfood.batch.config.MukbangCollectionProperties;
import com.recommendfood.batch.config.YoutubeQuotaTracker;
import com.recommendfood.batch.client.YoutubeMukbangClient;
import com.recommendfood.batch.client.YoutubeVideoMetadata;
import com.recommendfood.batch.service.MukbangCollectionResult;
import com.recommendfood.batch.entity.FoodCollectionCursor;
import com.recommendfood.batch.entity.MukbangSearchResult;
import com.recommendfood.batch.repository.FoodCollectionCursorRepository;
import com.recommendfood.batch.repository.FoodRepository;
import com.recommendfood.batch.repository.MukbangSearchResultRepository;
import com.recommendfood.batch.repository.MukbangVideoRepository;
import com.recommendfood.common.domain.Food;
import com.recommendfood.common.domain.MukbangVideo;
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
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
public class MukbangCollectionService {

    private static final int YOUTUBE_VIDEOS_LIST_BATCH_SIZE = 50;

    private final MukbangCollectionProperties properties;
    private final YoutubeMukbangClient youtubeClient;
    private final FoodRepository foodRepository;
    private final MukbangVideoRepository mukbangVideoRepository;
    private final MukbangSearchResultRepository searchResultRepository;
    private final FoodCollectionCursorRepository cursorRepository;
    private final ObjectMapper objectMapper;

    @Transactional
    public MukbangCollectionResult collect() {
        validateConfiguration();

        YoutubeQuotaTracker quotaTracker = new YoutubeQuotaTracker(properties.quotaLimitUnits());
        List<FoodSeed> selectedFoods = selectFoods(loadFoodSeeds());
        List<FoodSeed> processedFoods = new ArrayList<>();
        List<SearchSelection> selections = new ArrayList<>();

        for (FoodSeed food : selectedFoods) {
            if (!quotaTracker.canSpend(YoutubeQuotaTracker.SEARCH_LIST_COST)) {
                break;
            }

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
        for (List<String> batch : chunk(new ArrayList<>(selectedVideoIds), YOUTUBE_VIDEOS_LIST_BATCH_SIZE)) {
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

    private void validateConfiguration() {
        if (!StringUtils.hasText(properties.youtubeApiKey())) {
            throw new IllegalStateException("YOUTUBE_API_KEY is required for mukbang collection batch.");
        }
        if (properties.quotaLimitUnits() > 4000) {
            throw new IllegalStateException("mukbang.collection.quota-limit-units must not exceed 4000.");
        }
        if (properties.videosPerFood() < 1 || properties.videosPerFood() > 50) {
            throw new IllegalStateException("mukbang.collection.videos-per-food must be between 1 and 50.");
        }
        if (properties.foodLimitPerCategory() < 1) {
            throw new IllegalStateException("mukbang.collection.food-limit-per-category must be at least 1.");
        }
    }

    private List<FoodSeedCategory> loadFoodSeeds() {
        Path seedPath = resolveSeedPath();
        try {
            return objectMapper.readValue(
                    Files.readString(seedPath),
                    new TypeReference<List<FoodSeedCategory>>() {
                    }
            );
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to read food seed file: " + seedPath, exception);
        }
    }

    private Path resolveSeedPath() {
        Path configuredPath = Path.of(properties.seedFile());
        if (Files.exists(configuredPath)) {
            return configuredPath;
        }

        Path backendRelativePath = Path.of("backend").resolve(configuredPath).normalize();
        if (Files.exists(backendRelativePath)) {
            return backendRelativePath;
        }

        throw new IllegalStateException("Food seed file does not exist: " + properties.seedFile());
    }

    private List<FoodSeed> selectFoods(List<FoodSeedCategory> categories) {
        List<FoodSeed> selectedFoods = new ArrayList<>();
        for (FoodSeedCategory category : categories) {
            if (category.foods() == null || category.foods().isEmpty()) {
                continue;
            }

            FoodCollectionCursor cursor = cursorRepository.findByCategory(category.category())
                    .orElseGet(() -> cursorRepository.save(FoodCollectionCursor.create(category.category())));
            int startIndex = cursor.getNextIndex() % category.foods().size();
            int limit = Math.min(properties.foodLimitPerCategory(), category.foods().size());

            for (int offset = 0; offset < limit; offset++) {
                String foodName = category.foods().get((startIndex + offset) % category.foods().size());
                selectedFoods.add(new FoodSeed(category.category(), foodName));
            }
        }
        return selectedFoods;
    }

    private List<String> mergeSearchResults(FoodSeed food, String query, List<String> searchedVideoIds) {
        List<MukbangSearchResult> previousResults = searchResultRepository
                .findByCategoryAndFoodNameAndQueryOrderByResultOrderAsc(food.category(), food.name(), query);
        LinkedHashSet<String> mergedVideoIds = new LinkedHashSet<>(searchedVideoIds);
        previousResults.stream()
                .map(MukbangSearchResult::getVideoId)
                .forEach(mergedVideoIds::add);

        int order = 0;
        for (String videoId : mergedVideoIds) {
            int resultOrder = order++;
            MukbangSearchResult result = searchResultRepository
                    .findByCategoryAndFoodNameAndQueryAndVideoId(food.category(), food.name(), query, videoId)
                    .orElseGet(() -> MukbangSearchResult.create(
                            food.category(),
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

    private int upsertVideos(List<SearchSelection> selections, Map<String, YoutubeVideoMetadata> metadataById) {
        int upserted = 0;
        Instant collectedAt = Instant.now();

        for (SearchSelection selection : selections) {
            Food food = foodRepository.findByCategoryAndName(selection.food().category(), selection.food().name())
                    .orElseGet(() -> foodRepository.save(Food.create(selection.food().name(), selection.food().category())));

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

    private void moveCursors(List<FoodSeed> selectedFoods) {
        Map<String, Integer> selectedCountByCategory = new LinkedHashMap<>();
        for (FoodSeed food : selectedFoods) {
            selectedCountByCategory.merge(food.category(), 1, Integer::sum);
        }

        for (Map.Entry<String, Integer> entry : selectedCountByCategory.entrySet()) {
            FoodCollectionCursor cursor = cursorRepository.findByCategory(entry.getKey())
                    .orElseGet(() -> cursorRepository.save(FoodCollectionCursor.create(entry.getKey())));
            cursor.moveTo(cursor.getNextIndex() + entry.getValue());
        }
    }

    private static <T> List<List<T>> chunk(List<T> items, int size) {
        List<List<T>> chunks = new ArrayList<>();
        for (int start = 0; start < items.size(); start += size) {
            chunks.add(items.subList(start, Math.min(start + size, items.size())));
        }
        return chunks;
    }

    private record FoodSeedCategory(String category, List<String> foods) {
    }

    private record FoodSeed(String category, String name) {
    }

    private record SearchSelection(FoodSeed food, String query, List<String> videoIds) {
    }
}
