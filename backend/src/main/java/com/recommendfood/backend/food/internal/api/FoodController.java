package com.recommendfood.backend.food.internal.api;

import java.util.List;
import java.util.Set;

import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.recommendfood.backend.food.internal.application.FoodOptionService;
import com.recommendfood.backend.food.internal.application.FoodResponseMapper;
import com.recommendfood.backend.food.internal.records.FoodRecommendationOptionsResponse;
import com.recommendfood.backend.food.internal.records.FoodRecommendationResponse;
import com.recommendfood.backend.food.internal.application.FoodRecommendationResponseMapper;
import com.recommendfood.backend.food.internal.records.MukbangVideoResponse;
import com.recommendfood.backend.food.internal.application.FoodService;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;

/**
 * 음식 추천 API를 제공하는 컨트롤러 클래스.
 * <p>
 * 이 클래스는 "/api/foods" 경로로 매핑되며, 음식 추천과 관련된 요청을 처리한다.
 * 사용자는 추천 음식 데이터의 목록을 받아볼 수 있다.
 * </p>
 */
@Validated
@RestController
@RequestMapping("/api/foods")
@RequiredArgsConstructor
class FoodController {

    private final FoodService foodService;
    private final FoodOptionService foodOptionService;
    private final FoodRecommendationResponseMapper foodRecommendationResponseMapper;
    private final FoodResponseMapper foodResponseMapper;

    /**
     * 음식 추천 옵션 데이터를 반환하는 메서드.
     * <p>
     * 이 메서드는 사용 가능한 음식 추천 옵션들을 조회하여 반환한다.
     * 옵션은 국가 리스트와 카테고리 리스트 두 가지로 구분된다.
     * 국가 리스트는 해당 서비스에서 지원하는 음식 추천을 제공하는 국가명 목록이며,
     * 카테고리 리스트는 음식의 종류를 나타내는 카테고리명 목록이다.
     * </p>
     *가
     * @return {@code FoodRecommendationOptionsResponse} 객체로 반환되며,
     *         국가 목록과 카테고리 목록이 포함되어 있다.
     *         국가 목록은 서비스에서 지원하는 국가명들이며, 카테고리 목록은 음식 종류를 나타내는 명칭들이다.
     */
    @GetMapping("/recommendation-options")
    FoodRecommendationOptionsResponse recommendationOptions() {
        return new FoodRecommendationOptionsResponse(
                foodOptionService.countries(),
                foodOptionService.categories()
        );
    }

    /**
     * 사용자가 요청한 개수만큼의 랜덤 음식 추천 목록을 반환한다.
     *
     * @param limit 반환할 추천 음식의 최대 개수. 최소값은 1이며, 최대값은 10이다.
     *              기본값은 10으로 지정된다.
     * @return 요청된 개수만큼의 추천 음식 목록.
     *         각 추천 항목은 음식의 카테고리, 이름, 간단한 설명을 포함한다.
     */
    @GetMapping("/recommendations")
    List<FoodRecommendationResponse> recommendations(
            @RequestParam(defaultValue = "10") @Min(1) @Max(10) int limit,
            @RequestParam(required = false) Set<String> countryCodes,
            @RequestParam(required = false) Set<String> categoryCodes
    ) {
        return foodService.getRecommendedFoods(limit, countryCodes, categoryCodes).stream()
                .map(foodRecommendationResponseMapper::toResponse)
                .toList();
    }

    /**
     * 특정 음식 ID와 연관된 먹방 비디오 목록을 반환하는 메서드.
     * <p>
     * 클라이언트는 음식 ID를 제공하여 해당 음식과 관련된 먹방 비디오 정보를 요청할 수 있다.
     * 반환된 비디오 목록은 제목, 제작자, 업로드 시간, 좋아요 수, 조회 수, 썸네일 URL, 비디오 URL 등의 정보를 포함한다.
     * </p>
     *
     * @param foodId 음식의 고유 ID. 해당 ID를 기준으로 먹방 비디오를 조회한다.
     * @return 주어진 음식 ID에 대한 먹방 비디오 목록.
     *         비디오에 대한 정보는 {@code MukbangVideoResponse} 객체로 제공된다.
     */
    @GetMapping("/{foodId}/mukbang-videos")
    List<MukbangVideoResponse> mukbangVideos(
            @PathVariable long foodId,
            @RequestParam(defaultValue = "latest") String sort,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "10") @Min(1) @Max(50) int size
    ) {
        return foodService.getMukbangVideos(foodId, sort, page, size).stream()
                .map(foodResponseMapper::toResponse)
                .toList();
    }
}
