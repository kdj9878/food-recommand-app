package com.recommendfood.backend.food.internal.api;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletResponse;

import com.recommendfood.backend.common.JwtTokenService;
import com.recommendfood.backend.common.localization.ContentLanguageUnavailableException;
import com.recommendfood.backend.food.internal.application.*;
import com.recommendfood.backend.food.internal.records.*;
import com.recommendfood.backend.searchhistory.FoodRecommendationEventRecorder;
import com.recommendfood.common.localization.ContentLanguage;

/** 공개 일본어 차단과 독립적으로 컨트롤러 내부의 언어 전달 계약 검증. */
@ExtendWith(MockitoExtension.class)
class JapaneseFoodControllerTest {
    @Mock FoodService foodService;
    @Mock FoodOptionService foodOptionService;
    @Mock FoodRecommendationResponseMapper foodRecommendationResponseMapper;
    @Mock FoodResponseMapper foodResponseMapper;
    @Mock JwtTokenService jwtTokenService;
    @Mock ConsentAwareFoodRecommendationService recommendationService;
    @Mock FoodRecommendationEventRecorder recommendationEventRecorder;
    @InjectMocks FoodController controller;

    @Test
    void passesJapaneseToReadServices() {
        var ja = ContentLanguage.JAPANESE;
        controller.recommendationOptions(ja);
        controller.searchOptions(ja);
        controller.food(7L, ja);
        controller.search("すし", null, null, null, ja);
        when(foodService.countSearchFoods("すし", null, null, null, ja)).thenReturn(25L);
        assertThat(controller.searchCount("すし", null, null, null, ja).count()).isEqualTo(25);
        assertThat(controller.mukbangVideos(7L, "latest", 0, 10, ja)).isEmpty();
        verify(foodOptionService).japaneseRecommendationOptions();
        verify(foodOptionService).japaneseSearchOptions();
        verify(foodService).getFood(7L, ja);
        verify(foodService).searchFoods("すし", null, null, null, ja);
        verify(foodService).getMukbangVideos(7L, "latest", 0, 10, ja);
        verify(foodService, never()).getFood(7L);
    }

    @Test
    void recordsExposureForFinalJapaneseIdsInSelectedOrder() {
        var member = UUID.fromString("11111111-1111-1111-1111-111111111111");
        var selected = List.of(new FoodRecommendationSummary(7L, "JP", "RICE", "초밥", "설명", "image"));
        var localized = List.of(new FoodRecommendationSummary(7L, "和食", "ご飯", "寿司", "概要", "image"));
        var exposure = UUID.fromString("22222222-2222-2222-2222-222222222222");
        when(jwtTokenService.extractMemberId("Bearer token")).thenReturn(member);
        when(recommendationService.recommend(member, 1, null, null))
                .thenReturn(new FoodRecommendationResult(FoodRecommendationType.PERSONALIZED, selected));
        when(foodService.japaneseRecommendations(selected)).thenReturn(localized);
        when(recommendationEventRecorder.recordExposure(member, List.of(7L))).thenReturn(java.util.Optional.of(exposure));
        var response = new MockHttpServletResponse();
        controller.recommendations("Bearer token", 1, null, null, null, response, ContentLanguage.JAPANESE);
        var order = inOrder(foodService, recommendationEventRecorder);
        order.verify(foodService).japaneseRecommendations(selected);
        order.verify(recommendationEventRecorder).recordExposure(member, List.of(7L));
        verify(foodRecommendationResponseMapper).toResponse(localized.getFirst());
        assertThat(response.getHeader(FoodController.RECOMMENDATION_EXPOSURE_ID_HEADER)).isEqualTo(exposure.toString());
    }

    @Test
    void doesNotRecordExposureWhenJapaneseContentCannotBeProvided() {
        var member = UUID.fromString("11111111-1111-1111-1111-111111111111");
        var selected = List.of(new FoodRecommendationSummary(7L, "JP", "RICE", "초밥", "설명", "image"));
        when(jwtTokenService.extractMemberId("Bearer token")).thenReturn(member);
        when(recommendationService.recommend(member, 1, null, null))
                .thenReturn(new FoodRecommendationResult(FoodRecommendationType.PERSONALIZED, selected));
        when(foodService.japaneseRecommendations(selected)).thenThrow(new ContentLanguageUnavailableException());
        assertThatThrownBy(() -> controller.recommendations("Bearer token", 1, null, null, null,
                new MockHttpServletResponse(), ContentLanguage.JAPANESE))
                .isInstanceOf(ContentLanguageUnavailableException.class);
        verifyNoInteractions(recommendationEventRecorder, foodRecommendationResponseMapper);
    }
}
