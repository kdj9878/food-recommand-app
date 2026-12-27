package com.recommendfood.backend.food.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Map;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;

import com.recommendfood.backend.common.localization.ContentLanguageUnavailableException;
import com.recommendfood.backend.food.AiRecipeIngredientSummary;
import com.recommendfood.backend.food.internal.repository.FoodTranslationRepository;
import com.recommendfood.backend.food.internal.repository.FoodTranslationRepository.*;
import com.recommendfood.common.domain.Food;
import com.recommendfood.common.domain.FoodAiRecipeIngredient;
import com.recommendfood.common.localization.RecipeSourceFingerprint;

class JapaneseFoodQueryServiceTest {
    final FoodTranslationRepository repository = mock(FoodTranslationRepository.class);
    final FoodSummaryMapper mapper = new FoodSummaryMapper(mock(FoodOptionService.class),
            Clock.fixed(Instant.parse("2026-12-27T00:00:00Z"), ZoneOffset.UTC));
    final JapaneseFoodQueryService service = new JapaneseFoodQueryService(repository, mapper);
    final Food food = food(1L);

    @Test
    void detailsPublishApprovedOriginalVideosWithJapaneseMetadataOnly() {
        ready(List.of(food));
        when(repository.recipes(List.of(1L))).thenReturn(Map.of());
        var published = mock(com.recommendfood.common.domain.MukbangVideo.class);
        var blocked = mock(com.recommendfood.common.domain.MukbangVideo.class);
        when(published.isPublishable(any())).thenReturn(true);
        when(published.getTitle()).thenReturn("한국 영상 제목");
        when(published.getCreator()).thenReturn("한국 채널");
        when(published.getUploadedAt()).thenReturn(Instant.parse("2026-12-26T00:00:00Z"));
        food.getVideos().addAll(List.of(published, blocked));

        var detail = service.details(List.of(food)).getFirst();

        assertThat(detail.name()).isEqualTo("最後の検修本");
        assertThat(detail.videos()).singleElement().satisfies(video -> {
            assertThat(video.title()).isEqualTo("한국 영상 제목");
            assertThat(video.creator()).isEqualTo("한국 채널");
            assertThat(video.uploadedAgo()).isEqualTo("1日前");
        });
        verify(published).isPublishable(Instant.parse("2026-11-27T00:00:00Z"));
    }

    @Test
    void keepsSelectedOrderAndLastReviewedCoreText() {
        ready(List.of(food(2L), food));
        var result = service.recommendations(List.of(food(2L), food));
        assertThat(result).extracting(item -> item.id()).containsExactly(2L, 1L);
        assertThat(result).extracting(item -> item.name()).containsOnly("最後の検修本");
        assertThat(result.getFirst().cuisineType()).isEqualTo("韓国料理");
        verify(repository).foods(List.of(2L, 1L));
        verify(repository, never()).recipes(any());
    }

    @Test
    void detailsUseCodeLabelsAndOnlyACompleteMatchingRecipe() {
        ready(List.of(food));
        sourceRecipe();
        when(repository.recipes(List.of(1L))).thenReturn(Map.of(1L, translatedRecipe(RecipeSourceFingerprint.of(food.getAiRecipe()), 1, 1)));
        var detail = service.details(List.of(food)).getFirst();
        assertThat(detail.name()).isEqualTo("最後の検修本");
        assertThat(detail.tags()).containsExactly("熱い", "韓国料理", "ご飯");
        assertThat(detail.videos()).isEmpty();
        assertThat(detail.aiRecipe().serving()).isEqualTo("2人分");
        assertThat(detail.aiRecipe().cookingTimeMinutes()).isEqualTo(10);
        assertThat(detail.aiRecipe().ingredients().getFirst().name()).isEqualTo("ご飯");
        food.getAiRecipe().update("요약", "2인분", 11, "EASY", "CODEX_JSON",
                List.of(FoodAiRecipeIngredient.create("밥", "1공기")), List.of("섞기"));
        assertThat(service.details(List.of(food)).getFirst().aiRecipe()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"no-source", "no-translation", "stale", "ingredients", "steps"})
    void optionalRecipesNeverMixOldTranslationsWithDifferentSharedSource(String mode) {
        ready(List.of(food));
        if (!mode.equals("no-source")) sourceRecipe();
        String hash = mode.equals("no-source") || mode.equals("stale") ? "a".repeat(64) : RecipeSourceFingerprint.of(food.getAiRecipe());
        when(repository.recipes(List.of(1L))).thenReturn(mode.equals("no-translation") ? Map.of()
                : Map.of(1L, translatedRecipe(hash, mode.equals("ingredients") ? 0 : 1, mode.equals("steps") ? 0 : 1)));
        assertThat(service.details(List.of(food)).getFirst().aiRecipe()).isNull();
    }

    @Test
    void rejectsMissingCoreInsteadOfFallingBackToKoreanOrOmittingFood() {
        assertThatThrownBy(() -> service.requireReadyCatalog()).isInstanceOf(ContentLanguageUnavailableException.class);
        when(repository.catalogReady()).thenReturn(true);
        when(repository.foods(List.of(1L))).thenReturn(Map.of());
        when(repository.options()).thenReturn(new OptionNames(Map.of(), Map.of(), Map.of()));
        assertThatThrownBy(() -> service.recommendations(List.of(food))).isInstanceOf(ContentLanguageUnavailableException.class);
        assertThatThrownBy(() -> service.details(List.of(food))).isInstanceOf(ContentLanguageUnavailableException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"cuisine", "category", "tag"})
    void rejectsMissingRequiredOptionLabels(String missing) {
        ready(List.of(food));
        when(repository.recipes(List.of(1L))).thenReturn(Map.of());
        when(repository.options()).thenReturn(new OptionNames(missing.equals("cuisine") ? Map.of() : Map.of("KR", "韓国料理"),
                missing.equals("category") ? Map.of() : Map.of("RICE", "ご飯"),
                missing.equals("tag") ? Map.of() : Map.of("HOT", "熱い")));
        assertThatThrownBy(() -> service.details(List.of(food))).isInstanceOf(ContentLanguageUnavailableException.class);
    }

    @Test
    void emptySelectionsDoNotQueryOrPublishAnything() {
        assertThat(service.recommendations(List.of())).isEmpty();
        assertThat(service.details(List.of())).isEmpty();
        verifyNoInteractions(repository);
    }

    private void ready(List<Food> foods) {
        when(repository.catalogReady()).thenReturn(true);
        var texts = new java.util.HashMap<Long, FoodText>();
        foods.forEach(item -> texts.put(item.getId(), new FoodText("最後の検修本", "概要", "説明")));
        when(repository.foods(foods.stream().map(Food::getId).toList())).thenReturn(texts);
        when(repository.options()).thenReturn(new OptionNames(Map.of("KR", "韓国料理"), Map.of("RICE", "ご飯"), Map.of("HOT", "熱い")));
    }

    private static Food food(long id) {
        Food food = Food.create("현재 한국어", "rice-" + id, "KR", "RICE", "요약", "설명", List.of("HOT", "KR", "RICE"));
        ReflectionTestUtils.setField(food, "id", id);
        return food;
    }

    private void sourceRecipe() {
        food.updateAiRecipe("요약", "2인분", 10, "EASY", "CODEX_JSON",
                List.of(FoodAiRecipeIngredient.create("밥", "1공기")), List.of("섞기"));
    }

    private RecipeText translatedRecipe(String hash, int ingredients, int steps) {
        return new RecipeText("概要", "2人分", hash, ingredients == 0 ? List.of() : List.of(new AiRecipeIngredientSummary("ご飯", "200g")),
                steps == 0 ? List.of() : List.of("混ぜる"));
    }
}
