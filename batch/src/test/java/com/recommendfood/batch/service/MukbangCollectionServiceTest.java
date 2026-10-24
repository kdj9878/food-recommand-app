package com.recommendfood.batch.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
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
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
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
        Path seedDirectory = Files.createDirectory(tempDir.resolve("cuisines"));
        Files.writeString(seedDirectory.resolve("kr.json"), """
                {
                    "cuisineType": "KR",
                    "foods": [
                      {
                        "name": "김치찌개",
                        "englishName": "Kimchi Jjigae",
                        "category": "SOUP",
                        "shortDescription": "매콤한 찌개",
                        "description": "김치와 돼지고기를 넣고 끓인 찌개",
                        "tags": ["매운맛", "국물"],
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
                }
                """);
        Files.writeString(tempDir.resolve("kimchi-jjigae.png"), "image");
        MukbangCollectionProperties properties = new MukbangCollectionProperties(
                true,
                false,
                "0 0 * * * *",
                seedDirectory.toString(),
                tempDir.toString(),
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
                new ObjectMapper(),
                new LocalFoodImageAvailability(properties.foodImageDirectory())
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
        MukbangCollectionService service = service(properties("", 1, 1, 101, "missing"));

        assertThatThrownBy(service::collect)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("YOUTUBE_API_KEY is required for mukbang collection batch.");
    }

    @DisplayName("쿼터 제한이 4000을 초과하면 예외가 발생한다")
    @Test
    void collectThrowsExceptionWhenQuotaLimitExceedsMaximum() {
        MukbangCollectionService service = service(properties("api-key", 1, 1, 4001, "missing"));

        assertThatThrownBy(service::collect)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("mukbang.collection.quota-limit-units must not exceed 4000.");
    }

    @DisplayName("음식당 영상 개수가 허용 범위를 벗어나면 예외가 발생한다")
    @Test
    void collectThrowsExceptionWhenVideosPerFoodIsInvalid() {
        MukbangCollectionService service = service(properties("api-key", 0, 1, 101, "missing"));

        assertThatThrownBy(service::collect)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("mukbang.collection.videos-per-food must be between 1 and 50.");
    }

    @DisplayName("카테고리당 음식 개수가 1보다 작으면 예외가 발생한다")
    @Test
    void collectThrowsExceptionWhenFoodLimitPerCategoryIsInvalid() {
        MukbangCollectionService service = service(properties("api-key", 1, 0, 101, "missing"));

        assertThatThrownBy(service::collect)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("mukbang.collection.food-limit-per-category must be at least 1.");
    }

    @DisplayName("음식 시드 디렉터리가 설정되지 않으면 예외가 발생한다")
    @Test
    void collectThrowsExceptionWhenFoodSeedDirectoryIsBlank() {
        MukbangCollectionService service = service(properties("api-key", 1, 1, 101, ""));

        assertThatThrownBy(service::collect)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Food seed directory is not configured.");
    }

    @DisplayName("음식 시드 디렉터리가 없으면 예외가 발생한다")
    @Test
    void collectThrowsExceptionWhenFoodSeedDirectoryDoesNotExist() {
        Path seedDirectory = tempDir.resolve("missing-cuisines");
        MukbangCollectionService service = service(properties("api-key", 1, 1, 101, seedDirectory.toString()));

        assertThatThrownBy(service::collect)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Food seed directory does not exist: " + seedDirectory);
    }

    @DisplayName("음식 시드 디렉터리에 JSON 파일이 없으면 예외가 발생한다")
    @Test
    void collectThrowsExceptionWhenFoodSeedDirectoryIsEmpty() throws IOException {
        Path seedDirectory = Files.createDirectory(tempDir.resolve("empty-cuisines"));
        MukbangCollectionService service = service(properties("api-key", 1, 1, 101, seedDirectory.toString()));

        assertThatThrownBy(service::collect)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Food seed directory contains no JSON files: " + seedDirectory);
    }

    @DisplayName("시드 JSON을 읽을 수 없으면 파일 로드 예외가 발생한다")
    @Test
    void collectThrowsExceptionWhenFoodSeedJsonIsInvalid() throws IOException {
        Path seedDirectory = Files.createDirectory(tempDir.resolve("invalid-json"));
        Files.writeString(seedDirectory.resolve("kr.json"), "{");
        MukbangCollectionService service = service(properties("api-key", 1, 1, 101, seedDirectory.toString()));

        assertThatThrownBy(service::collect)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Failed to read food seed directory: " + seedDirectory)
                .hasCauseInstanceOf(IOException.class);
    }

    @DisplayName("유효하지 않은 요리 유형별 시드를 거부한다")
    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidSeedCases")
    void collectRejectsInvalidCuisineSeed(String description, String fileName, String seedJson, String expectedMessage)
            throws IOException {
        Path seedDirectory = Files.createDirectory(tempDir.resolve(description));
        Files.writeString(seedDirectory.resolve(fileName), seedJson);
        MukbangCollectionService service = service(properties("api-key", 1, 1, 101, seedDirectory.toString()));

        assertThatThrownBy(service::collect)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(expectedMessage);
    }

    private static Stream<Arguments> invalidSeedCases() {
        return Stream.of(
                Arguments.of("blank-cuisine", "kr.json", "{\"cuisineType\":\"\",\"foods\":[]}", "Cuisine type is required"),
                Arguments.of("wrong-file-name", "korea.json", validSeedJson(), "Food seed file name must match cuisine type"),
                Arguments.of("empty-foods", "kr.json", "{\"cuisineType\":\"KR\",\"foods\":[]}", "must contain foods"),
                Arguments.of("missing-food-field", "kr.json", validSeedJson().replace("\"김치찌개\"", "\"\""), "missing required fields"),
                Arguments.of("duplicate-food", "kr.json", duplicateFoodSeedJson(false), "Duplicate food seed key"),
                Arguments.of("duplicate-english-name", "kr.json", duplicateFoodSeedJson(true), "Duplicate food englishName"),
                Arguments.of("invalid-recipe", "kr.json", validSeedJson().replace("\"aiRecipe\": null", invalidRecipeJson()), "AI recipe has missing required fields"),
                Arguments.of("invalid-ingredient", "kr.json", validSeedJson().replace("\"aiRecipe\": null", invalidIngredientRecipeJson()), "AI recipe has invalid ingredient")
        );
    }

    @DisplayName("프로젝트의 모든 요리 유형별 시드 파일을 검증해 로드한다")
    @Test
    void collectLoadsProjectCuisineSeedFiles() {
        Path seedDirectory = Path.of(System.getProperty("user.dir"), "..", "seed", "cuisines").normalize();
        when(cursorRepository.findByCuisineType(anyString()))
                .thenAnswer(invocation -> Optional.of(FoodCollectionCursor.create(invocation.getArgument(0))));
        MukbangCollectionService service = service(properties("api-key", 1, 1, 99, seedDirectory.toString()));

        MukbangCollectionResult result = service.collect();

        assertThat(result.selectedFoods()).isZero();
        verify(cursorRepository, atLeast(6)).findByCuisineType(anyString());
    }

    @DisplayName("검색 쿼터가 부족하면 검색하지 않고 수집을 종료한다")
    @Test
    void collectStopsWithoutSearchWhenQuotaIsInsufficient() throws IOException {
        Path seedDirectory = Files.createDirectory(tempDir.resolve("cuisines"));
        Files.writeString(seedDirectory.resolve("kr.json"), """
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
                """);
        FoodCollectionCursor cursor = FoodCollectionCursor.create("KR");
        when(cursorRepository.findByCuisineType("KR")).thenReturn(Optional.of(cursor));
        MukbangCollectionService service = service(properties("api-key", 1, 1, 99, seedDirectory.toString()));

        MukbangCollectionResult result = service.collect();

        assertThat(result.selectedFoods()).isZero();
        assertThat(result.upsertedVideos()).isZero();
        assertThat(result.usedQuotaUnits()).isZero();
    }

    @DisplayName("이미지가 없는 신규 음식은 검색과 DB 반영을 건너뛴다")
    @Test
    void collectSkipsNewFoodWithoutImage() throws IOException {
        Path seedDirectory = Files.createDirectory(tempDir.resolve("new-food-without-image"));
        Files.writeString(seedDirectory.resolve("kr.json"), validSeedJson());
        FoodCollectionCursor cursor = FoodCollectionCursor.create("KR");
        when(cursorRepository.findByCuisineType("KR")).thenReturn(Optional.of(cursor));
        when(foodRepository.findByCuisineTypeAndCategoryAndName("KR", "SOUP", "김치찌개"))
                .thenReturn(Optional.empty());
        MukbangCollectionService service = service(properties("api-key", 1, 1, 101, seedDirectory.toString()));

        MukbangCollectionResult result = service.collect();

        assertThat(result.selectedFoods()).isZero();
        assertThat(result.upsertedVideos()).isZero();
        assertThat(result.usedQuotaUnits()).isZero();
        assertThat(cursor.getNextIndex()).isEqualTo(1);
        verifyNoInteractions(youtubeClient, searchResultRepository, mukbangVideoRepository);
        verify(foodRepository).findByCuisineTypeAndCategoryAndName("KR", "SOUP", "김치찌개");
    }

    @Test
    @DisplayName("저장소에 이미지가 있는 신규 음식은 검색하고 상대 이미지 경로로 저장한다")
    void collectRegistersNewFoodWithStorageImage() throws IOException {
        Path seedDirectory = Files.createDirectory(tempDir.resolve("remote-image"));
        Files.writeString(seedDirectory.resolve("kr.json"), validSeedJson());
        FoodImageAvailability availability = mock(FoodImageAvailability.class);
        when(availability.exists("kimchi-jjigae")).thenReturn(true);
        when(foodRepository.save(any(Food.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(cursorRepository.save(any(FoodCollectionCursor.class))).thenAnswer(invocation -> invocation.getArgument(0));

        MukbangCollectionResult result = service(
                properties("api-key", 1, 1, 101, seedDirectory.toString()), availability).collect();

        assertThat(result.selectedFoods()).isEqualTo(1);
        verify(availability).exists("kimchi-jjigae");
        verify(youtubeClient).searchVideoIds("api-key", "김치찌개 SOUP 먹방", 1);
        ArgumentCaptor<Food> saved = ArgumentCaptor.forClass(Food.class);
        verify(foodRepository).save(saved.capture());
        assertThat(saved.getValue().getImageUrl()).isEqualTo("/assets/images/foods/kimchi-jjigae.png");
    }

    @Test
    @DisplayName("저장소 확인 오류는 이미지 누락으로 건너뛰지 않고 커서 이동 전에 실패한다")
    void collectAbortsOnStorageFailureWithoutMovingCursor() throws IOException {
        Path seedDirectory = Files.createDirectory(tempDir.resolve("storage-error"));
        Files.writeString(seedDirectory.resolve("kr.json"), validSeedJson());
        FoodCollectionCursor cursor = FoodCollectionCursor.create("KR");
        when(cursorRepository.findByCuisineType("KR")).thenReturn(Optional.of(cursor));
        FoodImageAvailability availability = mock(FoodImageAvailability.class);
        IllegalStateException failure = new IllegalStateException("S3 unavailable");
        when(availability.exists("kimchi-jjigae")).thenThrow(failure);

        assertThatThrownBy(() -> service(properties("api-key", 1, 1, 101, seedDirectory.toString()), availability).collect())
                .isSameAs(failure);

        assertThat(cursor.getNextIndex()).isZero();
        verifyNoInteractions(youtubeClient, searchResultRepository, mukbangVideoRepository);
        verify(foodRepository, never()).save(any(Food.class));
        verify(cursorRepository, never()).save(any(FoodCollectionCursor.class));
    }

    @DisplayName("레시피와 메타데이터가 없어도 기존 음식 정보를 갱신하고 새 커서를 저장한다")
    @Test
    void collectUpdatesExistingFoodWithoutRecipeOrMetadataAndCreatesCursors() throws IOException {
        Path seedDirectory = Files.createDirectory(tempDir.resolve("existing-food"));
        Files.writeString(seedDirectory.resolve("kr.json"), validSeedJson());
        Food existingFood = Food.create(
                "김치찌개", "old-name", "KR", "SOUP", "이전 요약", "이전 설명", List.of("OLD")
        );
        when(cursorRepository.findByCuisineType("KR")).thenReturn(Optional.empty());
        when(cursorRepository.save(any(FoodCollectionCursor.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(youtubeClient.searchVideoIds("api-key", "김치찌개 SOUP 먹방", 1)).thenReturn(List.of("missing-video"));
        when(searchResultRepository.findByCuisineTypeAndFoodNameAndQueryOrderByResultOrderAsc(anyString(), anyString(), anyString()))
                .thenReturn(List.of());
        when(searchResultRepository.findByCuisineTypeAndFoodNameAndQueryAndVideoId(anyString(), anyString(), anyString(), anyString()))
                .thenReturn(Optional.empty());
        when(youtubeClient.fetchMetadata("api-key", List.of("missing-video"))).thenReturn(Map.of());
        when(foodRepository.findByCuisineTypeAndCategoryAndName("KR", "SOUP", "김치찌개"))
                .thenReturn(Optional.of(existingFood));
        FoodImageAvailability availability = mock(FoodImageAvailability.class);
        MukbangCollectionService service = service(properties("api-key", 1, 1, 101, seedDirectory.toString()), availability);

        MukbangCollectionResult result = service.collect();

        assertThat(result.selectedFoods()).isEqualTo(1);
        assertThat(result.upsertedVideos()).isZero();
        assertThat(existingFood.getEnglishName()).isEqualTo("kimchi-jjigae");
        assertThat(existingFood.getAiRecipe()).isNull();
        verifyNoInteractions(availability);
        verify(cursorRepository, times(2)).save(any(FoodCollectionCursor.class));
    }

    @DisplayName("검색 후 메타데이터 조회 쿼터가 부족하면 영상 조회를 중단한다")
    @Test
    void collectStopsBeforeMetadataFetchWhenQuotaIsExhausted() throws IOException {
        Path seedDirectory = Files.createDirectory(tempDir.resolve("quota-exhausted"));
        Files.writeString(seedDirectory.resolve("kr.json"), validSeedJson());
        FoodCollectionCursor cursor = FoodCollectionCursor.create("KR");
        when(cursorRepository.findByCuisineType("KR")).thenReturn(Optional.of(cursor));
        when(youtubeClient.searchVideoIds("api-key", "김치찌개 SOUP 먹방", 1)).thenReturn(List.of("video-1"));
        when(searchResultRepository.findByCuisineTypeAndFoodNameAndQueryOrderByResultOrderAsc(anyString(), anyString(), anyString()))
                .thenReturn(List.of());
        when(searchResultRepository.findByCuisineTypeAndFoodNameAndQueryAndVideoId(anyString(), anyString(), anyString(), anyString()))
                .thenReturn(Optional.empty());
        when(foodRepository.findByCuisineTypeAndCategoryAndName("KR", "SOUP", "김치찌개"))
                .thenReturn(Optional.of(Food.create(
                        "김치찌개", "kimchi-jjigae", "KR", "SOUP", "요약", "설명", List.of("SPICY")
                )));
        MukbangCollectionService service = service(properties("api-key", 1, 1, 100, seedDirectory.toString()));

        MukbangCollectionResult result = service.collect();

        assertThat(result.usedQuotaUnits()).isEqualTo(100);
        assertThat(result.upsertedVideos()).isZero();
    }

    private static String validSeedJson() {
        return """
                {
                  "cuisineType": "KR",
                  "foods": [{
                    "name": "김치찌개",
                    "englishName": "kimchi-jjigae",
                    "category": "SOUP",
                    "shortDescription": "매콤한 찌개",
                    "description": "김치와 돼지고기를 넣고 끓인 찌개",
                    "tags": ["SPICY"],
                    "aiRecipe": null
                  }]
                }
                """;
    }

    private static String duplicateFoodSeedJson(boolean changeSecondName) {
        String secondName = changeSecondName ? "된장찌개" : "김치찌개";
        return validSeedJson().replace(
                "]\n}",
                ", {\"name\":\"" + secondName + "\",\"englishName\":\"kimchi-jjigae\","
                        + "\"category\":\"SOUP\",\"shortDescription\":\"요약\",\"description\":\"설명\","
                        + "\"tags\":[\"MILD\"],\"aiRecipe\":null}]\n}"
        );
    }

    private static String invalidRecipeJson() {
        return "\"aiRecipe\":{\"summary\":\"\",\"serving\":\"2인분\",\"cookingTimeMinutes\":1,"
                + "\"difficulty\":\"EASY\",\"sourceType\":\"AI\",\"ingredients\":[{\"name\":\"김치\",\"amount\":\"1\"}],"
                + "\"steps\":[\"끓인다\"]}";
    }

    private static String invalidIngredientRecipeJson() {
        return "\"aiRecipe\":{\"summary\":\"요약\",\"serving\":\"2인분\",\"cookingTimeMinutes\":1,"
                + "\"difficulty\":\"EASY\",\"sourceType\":\"AI\",\"ingredients\":[{\"name\":\"\",\"amount\":\"1\"}],"
                + "\"steps\":[\"끓인다\"]}";
    }

    private MukbangCollectionService service(MukbangCollectionProperties properties) {
        return service(properties, new LocalFoodImageAvailability(properties.foodImageDirectory()));
    }

    private MukbangCollectionService service(MukbangCollectionProperties properties, FoodImageAvailability availability) {
        return new MukbangCollectionService(
                properties,
                youtubeClient,
                foodRepository,
                mukbangVideoRepository,
                searchResultRepository,
                cursorRepository,
                new ObjectMapper(),
                availability
        );
    }

    private MukbangCollectionProperties properties(
            String youtubeApiKey,
            int videosPerFood,
            int foodLimitPerCategory,
            int quotaLimitUnits,
            String seedDirectory
    ) {
        return new MukbangCollectionProperties(
                true,
                false,
                "0 0 * * * *",
                seedDirectory,
                tempDir.toString(),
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
