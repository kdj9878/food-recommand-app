package com.recommendfood.batch.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;
import com.recommendfood.batch.client.YoutubeMukbangClient;
import com.recommendfood.batch.client.YoutubeVideoMetadata;
import com.recommendfood.batch.config.MukbangCollectionProperties;
import com.recommendfood.batch.entity.FoodCollectionCursor;
import com.recommendfood.batch.entity.MukbangSearchResult;
import com.recommendfood.batch.repository.*;
import com.recommendfood.common.domain.Food;
import com.recommendfood.common.domain.FoodAiRecipeIngredient;
import com.recommendfood.common.domain.MukbangVideo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class MukbangCollectionServiceTest {
    private static final Instant NOW = Instant.parse("2026-11-15T00:00:00Z");
    @Mock YoutubeMukbangClient youtube;
    @Mock FoodRepository foods;
    @Mock MukbangVideoRepository videos;
    @Mock MukbangSearchResultRepository results;
    @Mock FoodCollectionCursorRepository cursors;

    private MukbangCollectionProperties properties(String key, int count, int limit, int quota) {
        return new MukbangCollectionProperties(true, false, "0 0 3 * * *",
                "https://example.invalid", "https://example.invalid/watch?v=", key,
                "{food} {category} 먹방", count, limit, quota);
    }

    private MukbangCollectionService service(int limit, int quota) {
        return service(properties("key", 50, limit, quota));
    }

    private MukbangCollectionService service(MukbangCollectionProperties properties) {
        return new MukbangCollectionService(properties, youtube, foods, videos, results, cursors,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private Food food(String name, String type) {
        return Food.create(name, "food-" + name, type, "SOUP", "관리 웹 설명", "상세 설명", List.of("MILD"));
    }

    private FoodCollectionCursor cursor(String type, int next) {
        var cursor = FoodCollectionCursor.create(type);
        cursor.moveTo(next);
        when(cursors.findByCuisineType(type)).thenReturn(Optional.of(cursor));
        return cursor;
    }

    private YoutubeVideoMetadata metadata(String id) {
        return new YoutubeVideoMetadata(id, "title", "creator", NOW.minusSeconds(3600),
                10L, 100L, "thumb", "url", com.recommendfood.common.domain.YoutubeAgeRestriction.NOT_RESTRICTED);
    }

    @Test
    void collectsDbFoodAndPreservesManagedData() {
        Food food = food("stew", "KR");
        food.updateAiRecipe("요약", "2인분", 20, "EASY", "CODEX_JSON",
                List.of(FoodAiRecipeIngredient.create("두부", "1모")), List.of("끓이기"));
        var recipe = food.getAiRecipe();
        when(foods.findAllByOrderByCuisineTypeAscIdAsc()).thenReturn(List.of(food));
        var cursor = cursor("KR", 0);
        when(youtube.searchVideoIds("key", "stew SOUP 먹방", 50)).thenReturn(List.of("new", "shared"));
        var previous = MukbangSearchResult.create("KR", "stew", "stew SOUP 먹방", "old", 0);
        when(results.findByCuisineTypeAndFoodNameAndQueryOrderByResultOrderAsc("KR", "stew", "stew SOUP 먹방"))
                .thenReturn(List.of(previous));
        when(results.findByCuisineTypeAndFoodNameAndQueryAndVideoId(eq("KR"), eq("stew"), eq("stew SOUP 먹방"), anyString()))
                .thenAnswer(call -> "old".equals(call.getArgument(3)) ? Optional.of(previous) : Optional.empty());
        when(youtube.fetchMetadata("key", List.of("new", "shared", "old")))
                .thenReturn(Map.of("new", metadata("new"), "old", metadata("old")));
        var existing = MukbangVideo.create(food, "old");
        when(videos.findByFoodAndVideoId(eq(food), anyString()))
                .thenAnswer(call -> "old".equals(call.getArgument(1)) ? Optional.of(existing) : Optional.empty());

        assertThat(service(5, 101).collect()).isEqualTo(new MukbangCollectionResult(1, 2, 101));

        assertThat(cursor.getNextIndex()).isEqualTo(1);
        assertThat(previous.getResultOrder()).isEqualTo(2);
        var saved = ArgumentCaptor.forClass(MukbangVideo.class);
        verify(videos, times(2)).save(saved.capture());
        assertThat(saved.getAllValues()).extracting(MukbangVideo::getVideoId).containsExactly("new", "old");
        assertThat(saved.getAllValues().getFirst().getScreeningStatus())
                .isEqualTo(com.recommendfood.common.domain.VideoScreeningStatus.PASS);
        assertThat(saved.getAllValues().getLast().getScreeningStatus())
                .isEqualTo(com.recommendfood.common.domain.VideoScreeningStatus.HOLD);
        assertThat(saved.getAllValues().getLast().getStrictSearchMatchedAt()).isNull();
        assertThat(saved.getAllValues()).allSatisfy(video -> {
            assertThat(video.getFood()).isSameAs(food);
            assertThat(video.getLastCollectedAt()).isEqualTo(NOW);
            assertThat(video.getTitle()).isEqualTo("title");
        });
        assertThat(food.getShortDescription()).isEqualTo("관리 웹 설명");
        assertThat(food.getDescription()).isEqualTo("상세 설명");
        assertThat(food.getTags()).containsExactly("MILD");
        assertThat(food.getImageUrl()).isEqualTo("/assets/images/foods/food-stew.png");
        assertThat(food.getAiRecipe()).isSameAs(recipe);
        assertThat(recipe.getSummary()).isEqualTo("요약");
        verify(foods, never()).save(any());
        verify(foods, never()).findByCuisineTypeAndCategoryAndName(anyString(), anyString(), anyString());
    }

    @Test
    void wrapsCursorAndHandlesNewCuisineCursor() {
        when(foods.findAllByOrderByCuisineTypeAscIdAsc()).thenReturn(List.of(
                food("first", "JP"), food("second", "JP"), food("third", "JP"), food("fourth", "KR")));
        var jp = cursor("JP", 5);
        var kr = FoodCollectionCursor.create("KR");
        when(cursors.findByCuisineType("KR")).thenReturn(Optional.empty(), Optional.of(kr));
        when(cursors.save(any())).thenReturn(kr);
        assertThat(service(2, 400).collect().selectedFoods()).isEqualTo(3);
        var order = inOrder(youtube);
        order.verify(youtube).searchVideoIds("key", "third SOUP 먹방", 50);
        order.verify(youtube).searchVideoIds("key", "first SOUP 먹방", 50);
        order.verify(youtube).searchVideoIds("key", "fourth SOUP 먹방", 50);
        assertThat(jp.getNextIndex()).isEqualTo(7);
        assertThat(kr.getNextIndex()).isEqualTo(1);
    }

    @Test
    void emptyDbDoesNotCallYoutubeOrCreateCursor() {
        assertThat(service(5, 4000).collect()).isEqualTo(new MukbangCollectionResult(0, 0, 0));
        verifyNoInteractions(youtube, videos, results, cursors);
    }

    @Test
    void quotaStopsBeforeNextCuisine() {
        when(foods.findAllByOrderByCuisineTypeAscIdAsc())
                .thenReturn(List.of(food("first", "JP"), food("second", "KR")));
        var jp = cursor("JP", 0);
        var kr = cursor("KR", 3);
        assertThat(service(1, 100).collect()).isEqualTo(new MukbangCollectionResult(1, 0, 100));
        assertThat(jp.getNextIndex()).isEqualTo(1);
        assertThat(kr.getNextIndex()).isEqualTo(3);
        verify(youtube, times(1)).searchVideoIds(anyString(), anyString(), anyInt());
    }

    @Test
    void batchesMetadataByFiftyAndDeduplicatesVideoIds() {
        when(foods.findAllByOrderByCuisineTypeAscIdAsc())
                .thenReturn(List.of(food("first", "KR"), food("second", "KR")));
        cursor("KR", 0);
        var ids = IntStream.range(0, 50).mapToObj(i -> "video-" + i).toList();
        when(youtube.searchVideoIds("key", "first SOUP 먹방", 50)).thenReturn(ids);
        when(youtube.searchVideoIds("key", "second SOUP 먹방", 50)).thenReturn(List.of("video-0", "extra"));
        assertThat(service(2, 202).collect().usedQuotaUnits()).isEqualTo(202);
        verify(youtube).fetchMetadata("key", ids);
        verify(youtube).fetchMetadata("key", List.of("extra"));
    }

    @Test
    void metadataQuotaExhaustionKeepsSearchResults() {
        when(foods.findAllByOrderByCuisineTypeAscIdAsc()).thenReturn(List.of(food("first", "KR")));
        var cursor = cursor("KR", 0);
        when(youtube.searchVideoIds(anyString(), anyString(), anyInt())).thenReturn(List.of("video"));
        assertThat(service(1, 100).collect()).isEqualTo(new MukbangCollectionResult(1, 0, 100));
        verify(results).save(any());
        verify(youtube, never()).fetchMetadata(anyString(), anyList());
        verifyNoInteractions(videos);
        assertThat(cursor.getNextIndex()).isEqualTo(1);
    }

    @Test
    void missingVideoResponseRevokesExistingApprovalWhileUnqueriedQuotaDoesNot() {
        var food = food("first", "KR");
        when(foods.findAllByOrderByCuisineTypeAscIdAsc()).thenReturn(List.of(food));
        cursor("KR", 0);
        when(youtube.searchVideoIds(anyString(), anyString(), anyInt())).thenReturn(List.of("missing"));
        var row = MukbangVideo.create(food, "missing");
        row.updateAgeRestriction(com.recommendfood.common.domain.YoutubeAgeRestriction.NOT_RESTRICTED, NOW);
        row.review(com.recommendfood.common.domain.VideoReviewStatus.APPROVED, "verified", NOW);
        // 검색만 가능한 할당량에서는 미조회 상태를 조회 실패로 바꾸지 않음
        service(1, 100).collect();
        assertThat(row.isPublishable()).isTrue();
        when(youtube.fetchMetadata("key", List.of("missing"))).thenReturn(Map.of());
        when(videos.findByFoodAndVideoId(food, "missing")).thenReturn(Optional.of(row));
        service(1, 101).collect();
        assertThat(row.getReviewStatus()).isEqualTo(com.recommendfood.common.domain.VideoReviewStatus.PENDING);
        assertThat(row.getYoutubeAgeRestriction()).isEqualTo(com.recommendfood.common.domain.YoutubeAgeRestriction.UNKNOWN);
    }

    @Test
    void externalFailureDoesNotAdvanceCursor() {
        when(foods.findAllByOrderByCuisineTypeAscIdAsc()).thenReturn(List.of(food("first", "KR")));
        var cursor = cursor("KR", 4);
        when(youtube.searchVideoIds(anyString(), anyString(), anyInt())).thenThrow(new IllegalStateException("YouTube"));
        assertThatThrownBy(() -> service(1, 100).collect()).hasMessage("YouTube");
        assertThat(cursor.getNextIndex()).isEqualTo(4);
        verifyNoInteractions(videos);
    }

    @ParameterizedTest
    @CsvSource({"'',50,5,4000", "key,50,5,4001", "key,0,5,100", "key,51,5,100", "key,50,0,100"})
    void rejectsInvalidSettingsBeforeDbAccess(String key, int count, int limit, int quota) {
        assertThatThrownBy(() -> service(properties(key, count, limit, quota)).collect())
                .isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(foods, youtube, videos, results, cursors);
    }
}
