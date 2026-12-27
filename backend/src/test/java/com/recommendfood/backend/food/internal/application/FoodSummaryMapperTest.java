package com.recommendfood.backend.food.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import java.text.DecimalFormatSymbols;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.util.ReflectionTestUtils;

import com.recommendfood.common.domain.Food;
import com.recommendfood.common.domain.FoodAiRecipeIngredient;
import com.recommendfood.common.domain.MukbangVideo;

class FoodSummaryMapperTest {

    private static final Instant NOW = Instant.parse("2026-11-24T12:00:00Z");
    private final FoodOptionService options = mock(FoodOptionService.class);
    private final FoodSummaryMapper mapper = new FoodSummaryMapper(options, Clock.fixed(NOW, ZoneOffset.UTC));

    @ParameterizedTest
    @CsvSource({"-1,今日", "0,今日", "1,1日前", "6,6日前", "7,1週間前", "29,4週間前",
            "30,1か月前", "364,12か月前", "365,1年前", "730,2年前"})
    void formatsOriginalVideoAgeInJapanese(long days, String expected) {
        var result = mapper.toMukbangVideoSummary(video(NOW.minus(Duration.ofDays(days)), 15000L, 1000L),
                com.recommendfood.common.localization.ContentLanguage.JAPANESE);
        assertThat(result.uploadedAgo()).isEqualTo(expected);
        assertThat(result.likes()).isEqualTo("1.5万");
        assertThat(result.views()).isEqualTo("1千");
        assertThat(result.title()).isEqualTo("영상 제목");
        assertThat(result.creator()).isEqualTo("제작자");
        assertThat(result.videoUrl()).isEqualTo("https://example.com/video");
    }

    @ParameterizedTest
    @CsvSource(value = {"NULL,0", "0,0", "999,999", "1000,1千", "9999,9千", "10000,1万",
            "15000,1.5万", "100000,10万"}, nullValues = "NULL")
    void formatsJapaneseCountBoundaries(Long count, String expected) {
        var result = mapper.toMukbangVideoSummary(video(NOW, count, count),
                com.recommendfood.common.localization.ContentLanguage.JAPANESE);
        assertThat(result.likes()).isEqualTo(expected);
        assertThat(result.views()).isEqualTo(expected);
    }

    @DisplayName("고정된 현재 시각을 기준으로 업로드 경과 일수의 경계를 표시한다")
    @ParameterizedTest
    @CsvSource({
            "-1, 오늘", "0, 오늘", "1, 1일 전", "6, 6일 전", "7, 1주 전",
            "29, 4주 전", "30, 1개월 전", "364, 12개월 전", "365, 1년 전", "730, 2년 전"
    })
    void formatsUploadAgeAtDayBoundaries(long days, String expected) {
        var video = video(NOW.minus(Duration.ofDays(days)), 0L, 0L);

        assertThat(mapper.toMukbangVideoSummary(video).uploadedAgo()).isEqualTo(expected);
    }

    @DisplayName("완료되지 않은 24시간은 오늘로 표시하고 정확한 경계부터 하루 전으로 표시한다")
    @Test
    void truncatesPartialDaysAtExactBoundary() {
        assertThat(mapper.toMukbangVideoSummary(video(NOW.minusSeconds(86_399), 0L, 0L)).uploadedAgo())
                .isEqualTo("오늘");
        assertThat(mapper.toMukbangVideoSummary(video(NOW.minusSeconds(86_400), 0L, 0L)).uploadedAgo())
                .isEqualTo("1일 전");
    }

    @DisplayName("좋아요와 조회수의 null 및 천·만 단위 경계를 유지한다")
    @ParameterizedTest
    @CsvSource(value = {
            "NULL, 0", "-1, -1", "0, 0", "999, 999", "1000, 1천", "9999, 9천",
            "10000, 1만", "15000, 1.5만", "99999, 10.0만", "100000, 10만", "125000, 12만"
    }, nullValues = "NULL")
    void formatsCountsWithoutChangingExistingRounding(Long count, String expected) {
        var summary = mapper.toMukbangVideoSummary(video(NOW, count, count));
        String localizedExpected = expected.replace('.', DecimalFormatSymbols.getInstance().getDecimalSeparator());

        assertThat(summary.likes()).isEqualTo(localizedExpected);
        assertThat(summary.views()).isEqualTo(localizedExpected);
        assertThat(summary.title()).isEqualTo("영상 제목");
        assertThat(summary.creator()).isEqualTo("제작자");
        assertThat(summary.thumbnailUrl()).isEqualTo("https://example.com/thumbnail.jpg");
        assertThat(summary.videoUrl()).isEqualTo("https://example.com/video");
    }

    @DisplayName("음식 상세는 옵션 이름의 우선순위와 알 수 없는 태그의 원본을 유지한다")
    @Test
    void mapsFoodDetailsAndFallsBackThroughTagOptionTypes() {
        given(options.cuisineTypeName("KR")).willReturn("한식");
        given(options.categoryName("RICE")).willReturn("밥");
        given(options.tagName("SPICY")).willReturn("매운맛");
        given(options.tagName("KR")).willReturn("");
        given(options.tagName("RICE")).willReturn("");
        given(options.tagName("UNKNOWN")).willReturn("");
        given(options.cuisineTypeName("RICE")).willReturn("");
        given(options.cuisineTypeName("UNKNOWN")).willReturn("");
        given(options.categoryName("UNKNOWN")).willReturn("");
        var food = Food.create("비빔밥", "bibimbap", "KR", "RICE", "짧은 설명", "상세 설명",
                List.of("SPICY", "KR", "RICE", "UNKNOWN"));
        ReflectionTestUtils.setField(food, "id", 1L);
        var approvedVideo = video(NOW.minus(Duration.ofDays(7)), 1_000L, 10_000L);
        given(approvedVideo.isPublishable(org.mockito.ArgumentMatchers.any(Instant.class))).willReturn(true);
        food.getVideos().add(approvedVideo);
        food.getVideos().add(MukbangVideo.create(food, "unreviewed"));
        food.updateAiRecipe("레시피 요약", "1인분", 10, "쉬움", "AI",
                List.of(FoodAiRecipeIngredient.create("밥", "1공기")), List.of("재료 섞기"));

        var summary = mapper.toSummary(food);
        var recommendation = mapper.toRecommendationSummary(food);

        assertThat(summary.name()).isEqualTo("비빔밥");
        assertThat(summary.cuisineType()).isEqualTo("한식");
        assertThat(summary.category()).isEqualTo("밥");
        assertThat(summary.shortDescription()).isEqualTo("짧은 설명");
        assertThat(summary.description()).isEqualTo("상세 설명");
        assertThat(summary.imageUrl()).isEqualTo(food.getImageUrl());
        assertThat(summary.tags()).containsExactly("매운맛", "한식", "밥", "UNKNOWN");
        assertThat(summary.videos()).singleElement().satisfies(video -> {
            assertThat(video.uploadedAgo()).isEqualTo("1주 전");
            assertThat(video.likes()).isEqualTo("1천");
            assertThat(video.views()).isEqualTo("1만");
        });
        assertThat(summary.aiRecipe().summary()).isEqualTo("레시피 요약");
        assertThat(summary.aiRecipe().serving()).isEqualTo("1인분");
        assertThat(summary.aiRecipe().cookingTimeMinutes()).isEqualTo(10);
        assertThat(summary.aiRecipe().difficulty()).isEqualTo("쉬움");
        assertThat(summary.aiRecipe().sourceType()).isEqualTo("AI");
        assertThat(summary.aiRecipe().ingredients()).singleElement().satisfies(ingredient -> {
            assertThat(ingredient.name()).isEqualTo("밥");
            assertThat(ingredient.amount()).isEqualTo("1공기");
        });
        assertThat(summary.aiRecipe().steps()).containsExactly("재료 섞기");
        assertThat(recommendation.name()).isEqualTo(summary.name());
        assertThat(recommendation.cuisineType()).isEqualTo(summary.cuisineType());
        assertThat(recommendation.category()).isEqualTo(summary.category());
        assertThat(recommendation.imageUrl()).isEqualTo(summary.imageUrl());
    }

    @DisplayName("AI 레시피가 없는 음식은 null 레시피와 빈 영상 목록을 유지한다")
    @Test
    void mapsFoodWithoutRecipeOrVideos() {
        var food = Food.create("밥", "rice", "KR", "RICE", "설명", "상세", List.of("MILD"));
        ReflectionTestUtils.setField(food, "id", 2L);
        given(options.tagName("MILD")).willReturn("순한맛");

        var summary = mapper.toSummary(food);

        assertThat(summary.aiRecipe()).isNull();
        assertThat(summary.videos()).isEmpty();
    }

    @Test
    void detailsExposeFreshAutomaticPassAndHideExpiredOrBlockedVideos() {
        var food = Food.create("밥", "rice", "KR", "RICE", "설명", "상세", List.of("MILD"));
        ReflectionTestUtils.setField(food, "id", 3L);
        given(options.tagName("MILD")).willReturn("순한맛");
        var cutoff = NOW.minus(Duration.ofDays(30));
        for (String title : List.of("fresh", "expired", "blocked")) {
            var row = MukbangVideo.create(food, title);
            row.updateMetadata(title, "creator", NOW, 1L, 1L, "thumb", "url", NOW);
            row.updateAgeRestriction(com.recommendfood.common.domain.YoutubeAgeRestriction.NOT_RESTRICTED, NOW);
            row.recordStrictSearchMatch("밥 먹방", title.equals("expired") ? cutoff.minusNanos(1) : cutoff);
            if (title.equals("blocked")) {
                row.review(com.recommendfood.common.domain.VideoReviewStatus.BLOCKED, "reported", NOW);
            }
            food.getVideos().add(row);
        }
        assertThat(mapper.toSummary(food).videos()).extracting(v -> v.title()).containsExactly("fresh");
        assertThat(mapper.toMukbangVideoSummaries(food, com.recommendfood.common.localization.ContentLanguage.JAPANESE))
                .extracting(v -> v.title()).containsExactly("fresh");
    }

    private MukbangVideo video(Instant uploadedAt, Long likes, Long views) {
        var video = mock(MukbangVideo.class);
        given(video.getTitle()).willReturn("영상 제목");
        given(video.getCreator()).willReturn("제작자");
        given(video.getUploadedAt()).willReturn(uploadedAt);
        given(video.getLikes()).willReturn(likes);
        given(video.getViews()).willReturn(views);
        given(video.getThumbnailUrl()).willReturn("https://example.com/thumbnail.jpg");
        given(video.getYoutubeUrl()).willReturn("https://example.com/video");
        return video;
    }
}
