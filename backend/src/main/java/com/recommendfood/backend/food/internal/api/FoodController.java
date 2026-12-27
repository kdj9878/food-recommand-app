package com.recommendfood.backend.food.internal.api;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.HttpHeaders;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestAttribute;
import com.recommendfood.backend.common.localization.ContentLanguageResolver;
import com.recommendfood.common.localization.ContentLanguage;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.recommendfood.backend.common.JwtTokenService;
import com.recommendfood.backend.food.internal.application.FoodOptionService;
import com.recommendfood.backend.food.internal.application.ConsentAwareFoodRecommendationService;
import com.recommendfood.backend.food.internal.application.FoodRecommendationResponseMapper;
import com.recommendfood.backend.food.internal.application.FoodResponseMapper;
import com.recommendfood.backend.food.internal.application.FoodService;
import com.recommendfood.backend.food.internal.records.FoodRecommendationOptionsResponse;
import com.recommendfood.backend.food.internal.records.FoodRecommendationResponse;
import com.recommendfood.backend.food.internal.records.FoodRecommendationSummary;
import com.recommendfood.backend.food.internal.records.FoodRecommendationResult;
import com.recommendfood.backend.food.internal.records.FoodRecommendationType;
import com.recommendfood.backend.food.internal.records.FoodResponse;
import com.recommendfood.backend.food.internal.records.FoodSearchOptionsResponse;
import com.recommendfood.backend.food.internal.records.MukbangVideoResponse;
import com.recommendfood.backend.searchhistory.FoodRecommendationEventRecorder;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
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

    static final String RECOMMENDATION_EXPOSURE_ID_HEADER =
            "X-Recommendation-Exposure-Id";

    private final FoodService foodService;
    private final FoodOptionService foodOptionService;
    private final FoodRecommendationResponseMapper foodRecommendationResponseMapper;
    private final FoodResponseMapper foodResponseMapper;
    private final JwtTokenService jwtTokenService;
    private final ConsentAwareFoodRecommendationService recommendationService;
    private final FoodRecommendationEventRecorder recommendationEventRecorder;

    /**
     * 음식 추천과 관련된 선택 옵션 목록을 반환하는 메서드.
     *
     * <p>
     * 요리 유형 옵션, 음식 카테고리 옵션의 두 가지 데이터를 포함한다.
     * 각각의 옵션 목록은 정렬된 {@code FoodOptionResponse} 객체로 구성된다.
     * </p>
     *
     * @param language 공통 웹 경계에서 결정한 표시 언어. 없으면 한국어
     * @return {@code FoodRecommendationOptionsResponse} 객체.
     *         포함된 데이터:
     *         <ul>
     *             <li>요리 유형 옵션 목록 ({@code cuisineTypes})</li>
     *             <li>음식 카테고리 옵션 목록 ({@code categories})</li>
     *         </ul>
     */
    @GetMapping("/recommendation-options")
    FoodRecommendationOptionsResponse recommendationOptions(
            @RequestAttribute(name = ContentLanguageResolver.REQUEST_ATTRIBUTE, required = false) ContentLanguage language) {
        if (language == ContentLanguage.JAPANESE) return foodOptionService.japaneseRecommendationOptions();
        return new FoodRecommendationOptionsResponse(
                foodOptionService.cuisineTypes(),
                foodOptionService.categories()
        );
    }

    /**
     * 음식 검색과 관련된 선택 옵션 목록을 반환하는 메서드.
     *
     * <p>
     * 요리 유형 옵션, 음식 카테고리 옵션, 태그 옵션의 데이터를 포함한다. 각각의 옵션 목록은 정렬된
     * 옵션 응답으로 구성되며, 태그에는 관리용 분류 코드도 포함한다.
     * </p>
     *
     * @param language 공통 웹 경계에서 결정한 표시 언어. 없으면 한국어
     * @return {@code FoodSearchOptionsResponse} 객체.
     *         포함된 데이터:
     *         <ul>
     *             <li>요리 유형 옵션 목록 ({@code cuisineTypes})</li>
     *             <li>음식 카테고리 옵션 목록 ({@code categories})</li>
     *             <li>태그 옵션 목록 ({@code tags})</li>
     *         </ul>
     */
    @GetMapping("/search-options")
    FoodSearchOptionsResponse searchOptions(
            @RequestAttribute(name = ContentLanguageResolver.REQUEST_ATTRIBUTE, required = false) ContentLanguage language) {
        if (language == ContentLanguage.JAPANESE) return foodOptionService.japaneseSearchOptions();
        return new FoodSearchOptionsResponse(
                foodOptionService.cuisineTypes(),
                foodOptionService.categories(),
                foodOptionService.tags()
        );
    }

    /**
     * 주어진 음식 ID를 기반으로 음식 정보를 조회하여 반환하는 메서드.
     *
     * <p>요청받은 음식 ID에 대응하는 음식 데이터를 서비스 계층에서 가져온 뒤,
     * {@code FoodResponse} 객체로 변환하여 반환한다.</p>
     *
     * @param foodId 조회할 음식의 고유 ID.
     *               해당 ID에 대한 음식 정보가 존재하지 않을 경우 예외가 발생할 수 있다.
     * @param language 공통 웹 경계에서 결정한 표시 언어. 없으면 한국어
     * @return 조회된 음식 정보를 담은 {@code FoodResponse} 객체.
     *         포함된 데이터는 음식 ID, 이름, 카테고리, 간단한 설명, 상세 설명,
     *         이미지 URL, 태그 목록, 먹방 비디오 목록, 레시피 단계 목록을 포함한다.
     */
    @GetMapping("/{foodId}")
    FoodResponse food(@PathVariable long foodId,
            @RequestAttribute(name = ContentLanguageResolver.REQUEST_ATTRIBUTE, required = false) ContentLanguage language) {
        return foodResponseMapper.toResponse(language == ContentLanguage.JAPANESE
                ? foodService.getFood(foodId, language) : foodService.getFood(foodId));
    }

    /**
     * 사용자가 입력한 검색 조건에 따라 음식 추천 목록을 반환하는 메서드.
     *
     * <p>다음 조건들을 바탕으로 검색이 이루어진다:</p>
     * <ul>
     *   <li>검색 키워드: 음식 이름에 키워드가 포함되는 경우.</li>
     *   <li>요리 유형 코드: 특정 요리 유형의 음식만 필터링.</li>
     *   <li>카테고리 코드: 특정 카테고리의 음식만 필터링.</li>
     *   <li>태그 코드: 특정 태그를 포함한 음식만 필터링.</li>
     * </ul>
     *
     * @param query 검색 키워드. 기본값은 빈 문자열이며, 키워드가 포함된 음식을 검색.
     * @param cuisineTypeCodes 필터링할 요리 유형 코드 목록. 선택값이며, 해당 요리 유형의 음식만 검색.
     * @param categoryCodes 필터링할 카테고리 코드 목록. 선택값이며, 해당 카테고리의 음식만 검색.
     * @param tagCodes 필터링할 태그 코드 목록. 선택값이며, 태그를 모두 포함하는 음식만 검색.
     * @param language 공통 웹 경계에서 결정한 검색 언어. 없으면 한국어
     * @return 검색 조건에 부합하는 음식 추천 목록. 각 항목은 {@code FoodRecommendationResponse} 객체로 반환.
     */
    @GetMapping("/search")
    List<FoodRecommendationResponse> search(
            @RequestParam(defaultValue = "") String query,
            @RequestParam(required = false) Set<String> cuisineTypeCodes,
            @RequestParam(required = false) Set<String> categoryCodes,
            @RequestParam(required = false) Set<String> tagCodes,
            @RequestAttribute(name = ContentLanguageResolver.REQUEST_ATTRIBUTE, required = false) ContentLanguage language
    ) {
        var foods = language == ContentLanguage.JAPANESE
                ? foodService.searchFoods(query, cuisineTypeCodes, categoryCodes, tagCodes, language)
                : foodService.searchFoods(query, cuisineTypeCodes, categoryCodes, tagCodes);
        return foods.stream()
                .map(foodRecommendationResponseMapper::toResponse)
                .toList();
    }

    /**
     * 검색 조건에 맞는 전체 음식 건수를 반환한다. 인증과 이력 기록 없이 호출 가능하다.
     *
     * @param language 공통 웹 경계에서 결정한 검색 언어. 없으면 한국어
     * @return 검색 조건에 맞는 전체 일치 건수
     */
    @GetMapping("/search/count")
    FoodSearchCountResponse searchCount(
            @RequestParam(defaultValue = "") String query,
            @RequestParam(required = false) Set<String> cuisineTypeCodes,
            @RequestParam(required = false) Set<String> categoryCodes,
            @RequestParam(required = false) Set<String> tagCodes,
            @RequestAttribute(name = ContentLanguageResolver.REQUEST_ATTRIBUTE, required = false) ContentLanguage language
    ) {
        return new FoodSearchCountResponse(
                language == ContentLanguage.JAPANESE
                        ? foodService.countSearchFoods(query, cuisineTypeCodes, categoryCodes, tagCodes, language)
                        : foodService.countSearchFoods(query, cuisineTypeCodes, categoryCodes, tagCodes)
        );
    }

    record FoodSearchCountResponse(long count) {}

    /**
     * 사용자가 요청한 개수만큼 음식 추천 목록을 반환한다.
     *
     * <p>유효한 인증 헤더와 현재 정책의 이력 활용 동의가 있으면 회원의 검색 선호도
     * 점수로 후보를 재정렬한다. 인증 정보가 없거나 이력 활용에 동의하지 않은 회원에게는
     * 개인 선호도 저장소를 조회하지 않고 공통 추천 목록을 반환한다.</p>
     *
     * @param authorizationHeader 선택적인 Bearer 인증 헤더
     * @param limit 반환할 추천 음식의 최대 개수. 최소값은 1이며, 최대값은 10이다.
     *              기본값은 10으로 지정된다.
     * @param cuisineTypeCodes 추천 대상 요리 유형 코드
     * @param categoryCodes 추천 대상 카테고리 코드
     * @param response 인증된 추천의 노출 식별자를 전달할 HTTP 응답
     * @param excludedFoodIds 최근 추천에서 제외할 음식 ID, 최대 30개
     * @param language 공통 웹 경계에서 결정한 표시 언어. 없으면 한국어
     * @return 요청된 개수만큼의 추천 음식 목록.
     *         각 추천 항목은 음식의 카테고리, 이름, 간단한 설명을 포함한다.
     */
    @GetMapping("/recommendations")
    List<FoodRecommendationResponse> recommendations(
            @RequestHeader(
                    value = HttpHeaders.AUTHORIZATION,
                    required = false
            ) String authorizationHeader,
            @RequestParam(defaultValue = "10") @Min(1) @Max(10) int limit,
            @RequestParam(required = false) Set<String> cuisineTypeCodes,
            @RequestParam(required = false) Set<String> categoryCodes,
            @RequestParam(required = false) @Size(max = 30) Set<@Min(1) Long> excludedFoodIds,
            HttpServletResponse response,
            @RequestAttribute(name = ContentLanguageResolver.REQUEST_ATTRIBUTE, required = false) ContentLanguage language
    ) {
        UUID memberId = authorizationHeader == null || authorizationHeader.isBlank()
                ? null
                : jwtTokenService.extractMemberId(authorizationHeader);
        FoodRecommendationResult result = excludedFoodIds == null || excludedFoodIds.isEmpty()
                ? recommendationService.recommend(memberId, limit, cuisineTypeCodes, categoryCodes)
                : recommendationService.recommendExcluding(
                        memberId, limit, cuisineTypeCodes, categoryCodes, excludedFoodIds
                );
        List<FoodRecommendationSummary> recommendations = result.recommendations();
        // 추천 ID·순서를 유지한 일본어 검수본 변환, 핵심 검수본 누락 시 응답 중단
        if (language == ContentLanguage.JAPANESE) recommendations = foodService.japaneseRecommendations(recommendations);
        // 노출 식별자 기록: 개인화 추천이면서 추천 목록이 비어있지 않은 경우에만 기록
        if (result.type() == FoodRecommendationType.PERSONALIZED
                && !recommendations.isEmpty()) {
            recommendationEventRecorder.recordExposure(
                    memberId,
                    recommendations.stream()
                            .map(FoodRecommendationSummary::id)
                            .toList()
            ).ifPresent(exposureId -> response.setHeader(
                    RECOMMENDATION_EXPOSURE_ID_HEADER,
                    exposureId.toString()
            ));
        }
        return recommendations.stream()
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
     * @param sort 대소문자 구분 없는 latest·likes·views 정렬 기준. 누락·공백·미지원 값은 latest
     * @param page 0부터 시작하는 페이지 번호. 기본값은 0
     * @param size 1~50 범위의 페이지 크기. 기본값은 10
     * @param language 공통 웹 경계에서 결정한 경과 시간·횟수의 표시 언어. null은 한국어
     * @return 주어진 음식 ID에 대한 먹방 비디오 목록.
     *         공개 조건을 정렬·페이징 전에 적용하며 제목·제작자·URL은 원문 유지.
     *         공개 가능한 영상이 없거나 음식 ID가 존재하지 않으면 빈 목록
     */
    @GetMapping("/{foodId}/mukbang-videos")
    List<MukbangVideoResponse> mukbangVideos(
            @PathVariable long foodId,
            @RequestParam(defaultValue = "latest") String sort,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "10") @Min(1) @Max(50) int size,
            @RequestAttribute(name = ContentLanguageResolver.REQUEST_ATTRIBUTE, required = false) ContentLanguage language
    ) {
        var videos = language == ContentLanguage.JAPANESE
                ? foodService.getMukbangVideos(foodId, sort, page, size, language)
                : foodService.getMukbangVideos(foodId, sort, page, size);
        return videos.stream()
                .map(foodResponseMapper::toResponse)
                .toList();
    }
}
