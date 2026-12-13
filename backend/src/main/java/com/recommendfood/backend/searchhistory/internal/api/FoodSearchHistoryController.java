package com.recommendfood.backend.searchhistory.internal.api;

import java.util.UUID;

import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.recommendfood.backend.common.JwtTokenService;
import com.recommendfood.backend.searchhistory.internal.application.FoodRecommendationEventService;
import com.recommendfood.backend.searchhistory.internal.application.FoodSelectionRecordResult;
import com.recommendfood.backend.searchhistory.internal.application.FoodSelectionEventService;
import com.recommendfood.backend.searchhistory.internal.application.FoodSelectionRecordCommand;
import com.recommendfood.backend.searchhistory.internal.application.FoodSearchHistoryService;
import com.recommendfood.backend.searchhistory.internal.application.FoodSearchRecordCommand;
import com.recommendfood.backend.common.localization.ContentLanguageResolver;
import com.recommendfood.common.localization.ContentLanguage;
import org.springframework.web.bind.annotation.RequestAttribute;
import com.recommendfood.backend.searchhistory.internal.application.FoodSearchRecordResult;
import com.recommendfood.backend.searchhistory.internal.records.FoodSelectionRecordRequest;
import com.recommendfood.backend.searchhistory.internal.records.FoodSelectionRecordResponse;
import com.recommendfood.backend.searchhistory.internal.records.FoodSearchRecordRequest;
import com.recommendfood.backend.searchhistory.internal.records.FoodSearchRecordResponse;

import jakarta.validation.Valid;

/**
 * 인증된 회원의 확정 음식 검색을 기록하는 API를 제공한다.
 */
@RestController
@RequestMapping("/api/me/food-searches")
class FoodSearchHistoryController {

    private final FoodSearchHistoryService service;
    private final FoodSelectionEventService selectionEventService;
    private final FoodRecommendationEventService recommendationEventService;
    private final JwtTokenService jwtTokenService;

    /**
     * 확정 검색 저장 Controller를 생성한다.
     *
     * @param service 검색 이력 애플리케이션 서비스
     * @param selectionEventService 음식 선택 이벤트 애플리케이션 서비스
     * @param recommendationEventService 추천 노출 및 선택 이벤트 서비스
     * @param jwtTokenService 액세스 토큰에서 회원 ID를 추출하는 서비스
     */
    FoodSearchHistoryController(
            FoodSearchHistoryService service,
            FoodSelectionEventService selectionEventService,
            FoodRecommendationEventService recommendationEventService,
            JwtTokenService jwtTokenService
    ) {
        this.service = service;
        this.selectionEventService = selectionEventService;
        this.recommendationEventService = recommendationEventService;
        this.jwtTokenService = jwtTokenService;
    }

    /**
     * 회원이 추천 결과에서 선택한 음식을 멱등하게 저장한다.
     *
     * @param authorization Bearer 액세스 토큰을 포함한 Authorization 헤더
     * @param exposureId 추천 응답 헤더로 전달된 노출 식별자
     * @param request 클라이언트 이벤트 ID, 음식 ID와 노출 위치
     * @return 최초 또는 중복 추천 선택 이벤트 정보
     */
    @PostMapping("/recommendation-exposures/{exposureId}/selections")
    FoodSelectionRecordResponse recordRecommendationSelection(
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @PathVariable UUID exposureId,
            @Valid @RequestBody FoodSelectionRecordRequest request
    ) {
        UUID memberId = jwtTokenService.extractMemberId(authorization);
        FoodSelectionRecordResult result =
                recommendationEventService.recordSelection(
                        memberId,
                        exposureId,
                        request.eventId(),
                        request.foodId(),
                        request.position()
                );
        return new FoodSelectionRecordResponse(
                result.eventId(),
                result.duplicate(),
                result.occurredAt(),
                result.recorded()
        );
    }

    /**
     * 확정 검색을 저장하거나 TTL 안의 기존 동일 검색 세션을 반환한다.
     *
     * @param authorization Bearer 액세스 토큰을 포함한 Authorization 헤더
     * @param request 검색 조건과 검색 결과 개수를 포함한 요청
     * @param language 공통 웹 경계에서 결정한 검색 언어. 본문의 임의 locale 대신 저장하며 없으면 한국어
     * @return 신규 또는 중복 검색 세션 식별자와 최초 검색 시각
     */
    @PostMapping
    FoodSearchRecordResponse record(
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @Valid @RequestBody FoodSearchRecordRequest request,
            @RequestAttribute(name = ContentLanguageResolver.REQUEST_ATTRIBUTE, required = false) ContentLanguage language
    ) {
        UUID memberId = jwtTokenService.extractMemberId(authorization);
        FoodSearchRecordResult result = service.record(memberId, new FoodSearchRecordCommand(
                request.query(),
                request.cuisineTypeCodes(),
                request.categoryCodes(),
                request.tagCodes(),
                request.resultCount(),
                language
        ));
        return new FoodSearchRecordResponse(
                result.searchSessionId(),
                result.duplicate(),
                result.searchedAt(),
                result.recorded()
        );
    }

    /**
     * 회원이 확정 검색 결과에서 선택한 음식을 멱등하게 저장한다.
     *
     * @param authorization Bearer 액세스 토큰을 포함한 Authorization 헤더
     * @param searchSessionId 선택이 발생한 검색 세션 식별자
     * @param request 클라이언트 이벤트 ID, 음식 ID와 노출 위치
     * @return 최초 또는 중복 선택 이벤트 정보
     */
    @PostMapping("/{searchSessionId}/selections")
    FoodSelectionRecordResponse recordSelection(
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @PathVariable UUID searchSessionId,
            @Valid @RequestBody FoodSelectionRecordRequest request
    ) {
        UUID memberId = jwtTokenService.extractMemberId(authorization);
        FoodSelectionRecordResult result = selectionEventService.record(
                memberId,
                searchSessionId,
                new FoodSelectionRecordCommand(
                        request.eventId(),
                        request.foodId(),
                        request.position()
                )
        );
        return new FoodSelectionRecordResponse(
                result.eventId(),
                result.duplicate(),
                result.occurredAt(),
                result.recorded()
        );
    }
}
