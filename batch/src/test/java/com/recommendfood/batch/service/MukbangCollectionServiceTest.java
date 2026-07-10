package com.recommendfood.batch.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.recommendfood.batch.client.YoutubeMukbangClient;
import com.recommendfood.batch.client.YoutubeVideoMetadata;
import com.recommendfood.batch.config.MukbangCollectionProperties;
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
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class MukbangCollectionServiceTest {

    @TempDir
    private Path tempDir;

    @Mock
    private YoutubeMukbangClient youtubeClient;

    @Mock
    private FoodRepository foodRepository;

    @Mock
    private MukbangVideoRepository mukbangVideoRepository;

    @Mock
    private MukbangSearchResultRepository searchResultRepository;

    @Mock
    private FoodCollectionCursorRepository cursorRepository;

    @DisplayName("시드 음식으로 검색 결과와 메타데이터를 수집해 음식, 검색 결과, 비디오를 저장한다")
    @Test
    void collectSavesSearchResultsAndVideos() throws IOException {
        Path seedFile = tempDir.resolve("foods.json");
        Path recipeSeedFile = tempDir.resolve("recipes.json");
        Files.writeString(seedFile, """
                [
                  {
                    "cuisineType": "KR",
                    "foods": [
                      {
                        "name": "김치찌개",
                        "englishName": "Kimchi Jjigae",
                        "category": "SOUP",
                        "shortDescription": "매콤한 찌개",
                        "description": "김치와 돼지고기를 넣고 끓인 찌개",
                        "tags": ["매운맛", "국물"]
                      }
                    ]
                  }
                ]
                """);
        Files.writeString(recipeSeedFile, """
                [
                  {
                    "cuisineType": "KR",
                    "category": "SOUP",
                    "name": "김치찌개",
                    "aiRecipe": {
                      "summary": "김치를 볶아 깊은 맛을 낸다",
                      "serving": "2인분",
                      "cookingTimeMinutes": 30,
                      "difficulty": "EASY",
                      "sourceType": "AI",
                      "ingredients": [
                        {"name": "김치", "amount": "200g"}
                      ],
                      "steps": ["김치를 볶는다", "물을 넣고 끓인다"]
                    }
                  }
                ]
                """);
        MukbangCollectionProperties properties = new MukbangCollectionProperties(
                true,
                false,
                "0 0 * * * *",
                seedFile.toString(),
                recipeSeedFile.toString(),
                "https://youtube.example",
                "https://www.youtube.com/watch?v={videoId}",
                "api-key",
                "{food} {category} 먹방",
                2,
                1,
                101
        );
        FoodCollectionCursor cursor = FoodCollectionCursor.create("KR");
        when(cursorRepository.findByCuisineType("KR")).thenReturn(Optional.of(cursor));
        when(youtubeClient.searchVideoIds("api-key", "김치찌개 SOUP 먹방", 2))
                .thenReturn(List.of("video-1", "video-2"));
        when(searchResultRepository.findByCuisineTypeAndFoodNameAndQueryOrderByResultOrderAsc(
                "KR",
                "김치찌개",
                "김치찌개 SOUP 먹방"
        )).thenReturn(List.of());
        when(searchResultRepository.findByCuisineTypeAndFoodNameAndQueryAndVideoId(anyString(), anyString(), anyString(), anyString()))
                .thenReturn(Optional.empty());
        when(foodRepository.findByCuisineTypeAndCategoryAndName("KR", "SOUP", "김치찌개"))
                .thenReturn(Optional.empty());
        when(foodRepository.save(any(Food.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(mukbangVideoRepository.findByFoodAndVideoId(any(Food.class), anyString()))
                .thenReturn(Optional.empty());
        when(mukbangVideoRepository.save(any(MukbangVideo.class))).thenAnswer(invocation -> invocation.getArgument(0));
        Instant uploadedAt = Instant.parse("2026-07-10T00:00:00Z");
        when(youtubeClient.fetchMetadata("api-key", List.of("video-1", "video-2")))
                .thenReturn(Map.of(
                        "video-1", new YoutubeVideoMetadata(
                                "video-1",
                                "김치찌개 먹방 1",
                                "creator-1",
                                uploadedAt,
                                10L,
                                100L,
                                "https://thumb.example/1.jpg",
                                "https://www.youtube.com/watch?v=video-1"
                        ),
                        "video-2", new YoutubeVideoMetadata(
                                "video-2",
                                "김치찌개 먹방 2",
                                "creator-2",
                                uploadedAt,
                                null,
                                200L,
                                "https://thumb.example/2.jpg",
                                "https://www.youtube.com/watch?v=video-2"
                        )
                ));
        MukbangCollectionService service = new MukbangCollectionService(
                properties,
                youtubeClient,
                foodRepository,
                mukbangVideoRepository,
                searchResultRepository,
                cursorRepository,
                new ObjectMapper()
        );

        MukbangCollectionResult result = service.collect();

        assertThat(result.selectedFoods()).isEqualTo(1);
        assertThat(result.upsertedVideos()).isEqualTo(2);
        assertThat(result.usedQuotaUnits()).isEqualTo(101);
        assertThat(cursor.getNextIndex()).isEqualTo(1);

        ArgumentCaptor<Food> foodCaptor = ArgumentCaptor.forClass(Food.class);
        verify(foodRepository).save(foodCaptor.capture());
        assertThat(foodCaptor.getValue().getName()).isEqualTo("김치찌개");
        assertThat(foodCaptor.getValue().getAiRecipe()).isNotNull();

        ArgumentCaptor<MukbangSearchResult> searchResultCaptor = ArgumentCaptor.forClass(MukbangSearchResult.class);
        verify(searchResultRepository, times(2)).save(searchResultCaptor.capture());
        assertThat(searchResultCaptor.getAllValues())
                .extracting(MukbangSearchResult::getVideoId)
                .containsExactly("video-1", "video-2");

        ArgumentCaptor<MukbangVideo> videoCaptor = ArgumentCaptor.forClass(MukbangVideo.class);
        verify(mukbangVideoRepository, times(2)).save(videoCaptor.capture());
        assertThat(videoCaptor.getAllValues())
                .extracting(MukbangVideo::getVideoId)
                .containsExactly("video-1", "video-2");
    }

    @DisplayName("유튜브 API 키가 없으면 예외가 발생한다")
    @Test
    void collectThrowsExceptionWhenYoutubeApiKeyIsBlank() {
        MukbangCollectionService service = service(properties("", 1, 1, 101, "missing.json", "missing-recipes.json"));

        assertThatThrownBy(service::collect)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("YOUTUBE_API_KEY is required for mukbang collection batch.");
    }

    @DisplayName("쿼터 제한이 4000을 초과하면 예외가 발생한다")
    @Test
    void collectThrowsExceptionWhenQuotaLimitExceedsMaximum() {
        MukbangCollectionService service = service(properties("api-key", 1, 1, 4001, "missing.json", "missing-recipes.json"));

        assertThatThrownBy(service::collect)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("mukbang.collection.quota-limit-units must not exceed 4000.");
    }

    @DisplayName("음식당 영상 개수가 허용 범위를 벗어나면 예외가 발생한다")
    @Test
    void collectThrowsExceptionWhenVideosPerFoodIsInvalid() {
        MukbangCollectionService service = service(properties("api-key", 0, 1, 101, "missing.json", "missing-recipes.json"));

        assertThatThrownBy(service::collect)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("mukbang.collection.videos-per-food must be between 1 and 50.");
    }

    @DisplayName("카테고리당 음식 개수가 1보다 작으면 예외가 발생한다")
    @Test
    void collectThrowsExceptionWhenFoodLimitPerCategoryIsInvalid() {
        MukbangCollectionService service = service(properties("api-key", 1, 0, 101, "missing.json", "missing-recipes.json"));

        assertThatThrownBy(service::collect)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("mukbang.collection.food-limit-per-category must be at least 1.");
    }

    @DisplayName("레시피 시드 파일이 설정되지 않으면 예외가 발생한다")
    @Test
    void collectThrowsExceptionWhenRecipeSeedFileIsBlank() {
        MukbangCollectionService service = service(properties("api-key", 1, 1, 101, "missing.json", ""));

        assertThatThrownBy(service::collect)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Recipe seed file is not configured.");
    }

    @DisplayName("레시피 시드 파일이 없으면 예외가 발생한다")
    @Test
    void collectThrowsExceptionWhenRecipeSeedFileDoesNotExist() {
        Path recipeSeedFile = tempDir.resolve("missing-recipes.json");
        MukbangCollectionService service = service(properties("api-key", 1, 1, 101, "missing.json", recipeSeedFile.toString()));

        assertThatThrownBy(service::collect)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Recipe seed file does not exist: " + recipeSeedFile);
    }

    @DisplayName("음식 시드 파일이 없으면 예외가 발생한다")
    @Test
    void collectThrowsExceptionWhenFoodSeedFileDoesNotExist() throws IOException {
        Path recipeSeedFile = tempDir.resolve("recipes.json");
        Files.writeString(recipeSeedFile, "[]");
        Path foodSeedFile = tempDir.resolve("missing-foods.json");
        MukbangCollectionService service = service(properties("api-key", 1, 1, 101, foodSeedFile.toString(), recipeSeedFile.toString()));

        assertThatThrownBy(service::collect)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Food seed file does not exist: " + foodSeedFile);
    }

    @DisplayName("검색 쿼터가 부족하면 검색하지 않고 수집을 종료한다")
    @Test
    void collectStopsWithoutSearchWhenQuotaIsInsufficient() throws IOException {
        Path seedFile = tempDir.resolve("foods.json");
        Path recipeSeedFile = tempDir.resolve("recipes.json");
        Files.writeString(seedFile, """
                [
                  {
                    "cuisineType": "KR",
                    "foods": [
                      {
                        "name": "김치찌개",
                        "englishName": "Kimchi Jjigae",
                        "category": "SOUP",
                        "shortDescription": "매콤한 찌개",
                        "description": "김치와 돼지고기를 넣고 끓인 찌개",
                        "tags": ["매운맛"]
                      }
                    ]
                  }
                ]
                """);
        Files.writeString(recipeSeedFile, "[]");
        FoodCollectionCursor cursor = FoodCollectionCursor.create("KR");
        when(cursorRepository.findByCuisineType("KR")).thenReturn(Optional.of(cursor));
        MukbangCollectionService service = service(properties("api-key", 1, 1, 99, seedFile.toString(), recipeSeedFile.toString()));

        MukbangCollectionResult result = service.collect();

        assertThat(result.selectedFoods()).isZero();
        assertThat(result.upsertedVideos()).isZero();
        assertThat(result.usedQuotaUnits()).isZero();
    }

    private MukbangCollectionService service(MukbangCollectionProperties properties) {
        return new MukbangCollectionService(
                properties,
                youtubeClient,
                foodRepository,
                mukbangVideoRepository,
                searchResultRepository,
                cursorRepository,
                new ObjectMapper()
        );
    }

    private MukbangCollectionProperties properties(
            String youtubeApiKey,
            int videosPerFood,
            int foodLimitPerCategory,
            int quotaLimitUnits,
            String seedFile,
            String recipeSeedFile
    ) {
        return new MukbangCollectionProperties(
                true,
                false,
                "0 0 * * * *",
                seedFile,
                recipeSeedFile,
                "https://youtube.example",
                "https://www.youtube.com/watch?v={videoId}",
                youtubeApiKey,
                "{food} {category} 먹방",
                videosPerFood,
                foodLimitPerCategory,
                quotaLimitUnits
        );
    }
}
