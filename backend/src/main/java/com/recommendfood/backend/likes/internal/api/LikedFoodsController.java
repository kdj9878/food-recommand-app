package com.recommendfood.backend.likes.internal.api;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestAttribute;
import com.recommendfood.backend.common.localization.ContentLanguageResolver;
import com.recommendfood.common.localization.ContentLanguage;
import org.springframework.web.bind.annotation.RestController;

import com.recommendfood.backend.common.JwtTokenService;
import com.recommendfood.backend.likes.internal.application.LikedFoodResponseMapper;
import com.recommendfood.backend.likes.internal.application.LikedFoodsService;
import com.recommendfood.backend.likes.internal.records.LikedFoodResponse;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/me/liked-foods")
@RequiredArgsConstructor
class LikedFoodsController {

    private final LikedFoodsService likedFoodsService;
    private final LikedFoodResponseMapper likedFoodResponseMapper;
    private final JwtTokenService jwtTokenService;

    /**
     * 사용자가 좋아요한 음식 목록을 조회한다.
     * <p>
     * 이 메서드는 클라이언트에서 전달받은 인증 헤더를 이용해 현재 사용자의 회원 ID를 추출한 후,
     * 해당 회원이 좋아요를 누른 음식 목록을 반환한다. 반환된 음식 목록은 각 음식의 정보를 담고 있다.
     * </p>
     *
     * @param authorizationHeader 요청 헤더에 포함된 인증 토큰 (Bearer 토큰 형식)
     * @param language 공통 웹 경계에서 결정한 표시 언어. 없으면 한국어
     * @return 사용자가 좋아요를 누른 음식 목록의 {@link LikedFoodResponse} 리스트
     * @throws IllegalArgumentException 인증 토큰이 없거나, 유효하지 않은 경우 발생
     */
    @GetMapping
    List<LikedFoodResponse> likedFoods(@RequestHeader(HttpHeaders.AUTHORIZATION) String authorizationHeader,
            @RequestAttribute(name = ContentLanguageResolver.REQUEST_ATTRIBUTE, required = false) ContentLanguage language) {
        UUID memberId = jwtTokenService.extractMemberId(authorizationHeader);
        var foods = language == ContentLanguage.JAPANESE
                ? likedFoodsService.getLikedFoods(memberId, language) : likedFoodsService.getLikedFoods(memberId);
        return foods.stream()
                .map(likedFoodResponseMapper::toResponse)
                .toList();
    }

    /**
     * 사용자가 특정 음식을 좋아요로 추가한다.
     * <p>
     * 클라이언트로부터 전달받은 인증 헤더를 통해 회원 ID를 추출한 후,
     * 해당 회원 ID와 전달받은 음식 ID를 사용하여 좋아요 목록에 음식을 추가한다.
     * 이미 해당 음식을 좋아요로 추가한 경우, 작업을 수행하지 않고 반환한다.
     * 성공적으로 작업이 완료되면 상태 코드 204를 반환한다.
     * </p>
     *
     * @param authorizationHeader 요청 헤더에 포함된 인증 토큰 (Bearer 토큰 형식)
     * @param foodId 좋아요를 추가하려는 음식의 고유 식별자
     * @return 상태 코드 204를 포함하는 빈 응답 객체
     * @throws IllegalArgumentException 인증 토큰이 없거나 유효하지 않은 경우 발생
     */
    @PostMapping("/{foodId}")
    ResponseEntity<Void> addLikedFood(
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorizationHeader,
            @PathVariable long foodId
    ) {
        likedFoodsService.addLikedFood(jwtTokenService.extractMemberId(authorizationHeader), foodId);
        return ResponseEntity.noContent().build();
    }

    /**
     * 사용자가 특정 음식을 좋아요 목록에서 제거한다.
     * <p>
     * 클라이언트로부터 전달받은 인증 헤더를 통해 회원 ID를 추출한 후,
     * 해당 회원 ID와 전달받은 음식 ID를 사용하여 좋아요 목록에서 해당 음식을 삭제한다.
     * 성공적으로 작업이 완료되면 상태 코드 204를 반환한다.
     * </p>
     *
     * @param authorizationHeader 요청 헤더에 포함된 인증 토큰 (Bearer 토큰 형식)
     * @param foodId 좋아요 목록에서 제거하려는 음식의 고유 식별자
     * @return 상태 코드 204를 포함하는 빈 응답 객체
     * @throws IllegalArgumentException 인증 토큰이 없거나 유효하지 않은 경우 발생
     */
    @DeleteMapping("/{foodId}")
    ResponseEntity<Void> removeLikedFood(
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorizationHeader,
            @PathVariable long foodId
    ) {
        likedFoodsService.removeLikedFood(jwtTokenService.extractMemberId(authorizationHeader), foodId);
        return ResponseEntity.noContent().build();
    }
}
