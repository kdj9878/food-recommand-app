package com.recommendfood.backend.likes.internal.api;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.recommendfood.backend.common.JwtTokenService;
import com.recommendfood.backend.common.FoodImageUrlResolver;
import com.recommendfood.backend.common.ApiAuthenticationException;
import com.recommendfood.backend.food.FoodSummary;
import com.recommendfood.backend.likes.internal.application.LikedFoodResponseMapper;
import com.recommendfood.backend.likes.internal.application.LikedFoodsService;

@WebMvcTest(controllers = LikedFoodsController.class,
        properties = "app.assets.food-images-base-url=https://cdn.example.test")
@Import({LikedFoodResponseMapper.class, FoodImageUrlResolver.class})
class LikedFoodsControllerTest {

    private static final String AUTHORIZATION = "Bearer access-token";
    private static final UUID MEMBER_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private LikedFoodsService likedFoodsService;

    @MockitoBean
    private JwtTokenService jwtTokenService;

    @DisplayName("좋아요 목록 조회는 인증 헤더의 회원 ID로 좋아요 음식을 반환한다")
    @Test
    void likedFoodsReturnsCurrentMembersFoods() throws Exception {
        given(jwtTokenService.extractMemberId(AUTHORIZATION)).willReturn(MEMBER_ID);
        given(likedFoodsService.getLikedFoods(MEMBER_ID))
                .willReturn(List.of(new FoodSummary(
                        1L,
                        "Kimchi Jjigae",
                        "KR",
                        "SOUP",
                        "Spicy stew",
                        "A spicy kimchi stew.",
                        "/assets/images/foods/kimchi-jjigae.png",
                        List.of("SPICY"),
                        List.of(),
                        null
                )));

        mockMvc.perform(get("/api/me/liked-foods").header(HttpHeaders.AUTHORIZATION, AUTHORIZATION))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].name").value("Kimchi Jjigae"))
                .andExpect(jsonPath("$[0].cuisineType").value("KR"))
                .andExpect(jsonPath("$[0].category").value("SOUP"))
                .andExpect(jsonPath("$[0].imageUrl").value("https://cdn.example.test/assets/images/foods/webp-v1/kimchi-jjigae.webp"));

        verify(jwtTokenService).extractMemberId(AUTHORIZATION);
        verify(likedFoodsService).getLikedFoods(MEMBER_ID);
    }

    @Test
    void internalJapaneseRequestPassesLanguageToLikesService() {
        var ja = com.recommendfood.common.localization.ContentLanguage.JAPANESE;
        given(jwtTokenService.extractMemberId(AUTHORIZATION)).willReturn(MEMBER_ID);
        given(likedFoodsService.getLikedFoods(MEMBER_ID, ja)).willReturn(List.of());
        var controller = new LikedFoodsController(likedFoodsService,
                org.mockito.Mockito.mock(LikedFoodResponseMapper.class), jwtTokenService);
        org.assertj.core.api.Assertions.assertThat(controller.likedFoods(AUTHORIZATION, ja)).isEmpty();
        verify(likedFoodsService).getLikedFoods(MEMBER_ID, ja);
    }

    @DisplayName("좋아요 추가는 인증 헤더의 회원 ID와 음식 ID로 처리한다")
    @Test
    void addLikedFoodUsesMemberIdFromAuthorizationHeader() throws Exception {
        given(jwtTokenService.extractMemberId(AUTHORIZATION)).willReturn(MEMBER_ID);

        mockMvc.perform(post("/api/me/liked-foods/7").header(HttpHeaders.AUTHORIZATION, AUTHORIZATION))
                .andExpect(status().isNoContent());

        verify(likedFoodsService).addLikedFood(MEMBER_ID, 7L);
    }

    @DisplayName("좋아요 삭제는 인증 헤더의 회원 ID와 음식 ID로 처리한다")
    @Test
    void removeLikedFoodUsesMemberIdFromAuthorizationHeader() throws Exception {
        given(jwtTokenService.extractMemberId(AUTHORIZATION)).willReturn(MEMBER_ID);

        mockMvc.perform(delete("/api/me/liked-foods/7").header(HttpHeaders.AUTHORIZATION, AUTHORIZATION))
                .andExpect(status().isNoContent());

        verify(likedFoodsService).removeLikedFood(MEMBER_ID, 7L);
    }

    @DisplayName("좋아요 목록 조회에서 인증 헤더가 유효하지 않으면 401을 반환한다")
    @Test
    void likedFoodsRejectsInvalidAuthorizationHeader() throws Exception {
        given(jwtTokenService.extractMemberId("invalid")).willThrow(new ApiAuthenticationException("인증 토큰이 없습니다."));

        mockMvc.perform(get("/api/me/liked-foods").header(HttpHeaders.AUTHORIZATION, "invalid"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("인증 토큰이 없습니다."));
    }
}
