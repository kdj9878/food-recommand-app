package com.recommendfood.backend.member.internal.api;

import java.util.Set;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.recommendfood.backend.common.JwtTokenService;
import com.recommendfood.backend.member.internal.application.MemberService;
import com.recommendfood.backend.member.internal.domain.MemberProfile;
import com.recommendfood.backend.member.internal.records.MemberProfileCommand;
import com.recommendfood.backend.member.internal.records.MemberProfileResponse;
import com.recommendfood.backend.member.internal.records.MemberRecommendationPreferencesCommand;
import com.recommendfood.backend.member.internal.records.MemberRecommendationPreferencesResponse;

@RestController
@RequestMapping("/api/me")
class MemberController {
    private final MemberService memberService;
    private final JwtTokenService jwtTokenService;

    MemberController(MemberService memberService, JwtTokenService jwtTokenService) {
        this.memberService = memberService;
        this.jwtTokenService = jwtTokenService;
    }

    /**
     * 회원 프로필 정보를 조회하는 메서드.
     *
     * <p>요청 헤더에 포함된 인증 토큰을 통해 회원 ID를 추출한 후, 해당 회원의 프로필 정보를 조회하여 반환합니다.
     * 반환되는 프로필 정보는 이름, 성별, 출생 연도로 구성됩니다.</p>
     *
     * @param authorization 요청 헤더에 포함된 인증 토큰. 회원 식별자를 추출하는 데 사용됩니다.
     * @return 조회된 회원의 프로필 정보를 담고 있는 응답 객체. 이름, 성별, 출생 연도를 포함합니다.
     */
    @GetMapping("/profile")
    MemberProfileResponse profile(
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization
    ) {
        MemberProfile member = memberService.getProfile(jwtTokenService.extractMemberId(authorization));
        return new MemberProfileResponse(member.getName(), member.getGender(), member.getBirthYear());
    }

    /**
     * 회원 프로필 정보를 업데이트하는 메서드.
     *
     * @param authorization 인증 토큰 헤더 값. 회원의 식별자를 추출하기 위해 사용됨.
     * @param request 업데이트할 프로필 정보가 포함된 요청 객체. 이름, 성별, 출생 연도를 포함.
     * @return 업데이트된 회원 프로필 정보를 반환. 이름, 성별, 출생 연도를 포함.
     */
    @PatchMapping("/profile")
    MemberProfileResponse update(
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @Valid @RequestBody UpdateProfileRequest request
    ) {
        MemberProfile member = memberService.updateProfile(
                jwtTokenService.extractMemberId(authorization),
                new MemberProfileCommand(request.name(), request.gender(), request.birthYear())
        );
        return new MemberProfileResponse(member.getName(), member.getGender(), member.getBirthYear());
    }

    /**
     * 회원 추천 설정 정보를 조회하는 메서드.
     *
     * <p>인증 토큰을 통해 요청한 회원의 추천 설정 정보를 조회한 후 반환합니다.
     * 추천 설정 정보는 선호하는 요리 유형 코드와 카테고리 코드로 구성됩니다.</p>
     *
     * @param authorization 요청 헤더에 포함된 인증 토큰 (Bearer 토큰 형식).
     *                      회원 식별자를 추출하는 데 사용됩니다.
     * @return 회원의 추천 설정 정보를 포함하는 응답 객체.
     *         선호하는 요리 유형 코드와 카테고리 코드가 포함됩니다.
     */
    @GetMapping("/profile/recommendation-preferences")
    MemberRecommendationPreferencesResponse recommendationPreferences(
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization
    ) {
        return toResponse(memberService.getRecommendationPreferences(
                jwtTokenService.extractMemberId(authorization)
        ));
    }

    /**
     * 회원 추천 설정 정보를 업데이트하는 메서드.
     *
     * <p>인증 토큰을 통해 요청한 회원의 추천 설정 정보를 업데이트하고, 업데이트된 정보를 반환합니다.
     * 추천 설정 정보는 선호하는 요리 유형 코드와 카테고리 코드로 구성됩니다.</p>
     *
     * @param authorization 요청 헤더에 포함된 인증 토큰 (Bearer 토큰 형식).
     *                      회원 식별자를 추출하는 데 사용됩니다.
     * @param request 업데이트할 추천 설정 정보가 포함된 요청 객체.
     *                선호하는 요리 유형 코드와 카테고리 코드가 포함됩니다.
     * @return 회원의 업데이트된 추천 설정 정보를 포함한 응답 객체.
     *         선호하는 요리 유형 코드와 카테고리 코드가 포함됩니다.
     */
    @PatchMapping("/profile/recommendation-preferences")
    MemberRecommendationPreferencesResponse updateRecommendationPreferences(
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @Valid @RequestBody UpdateRecommendationPreferencesRequest request
    ) {
        return toResponse(memberService.updateRecommendationPreferences(
                jwtTokenService.extractMemberId(authorization),
                new MemberRecommendationPreferencesCommand(request.cuisineTypeCodes(), request.categoryCodes())
        ));
    }

    /**
     * 회원 탈퇴를 처리하는 메서드.
     *
     * <p>클라이언트 요청 헤더에 포함된 인증 토큰에서 회원 ID를 추출하여
     * 해당 회원의 계정을 삭제합니다.</p>
     *
     * @param authorization 요청 헤더에 포함된 인증 토큰 (Bearer 토큰 형식).
     *                      회원 식별자를 추출하는 데 사용됩니다.
     * @return 회원 탈퇴 요청 처리 완료 후 HTTP 응답으로 204 No Content를 반환합니다.
     */
    @DeleteMapping
    ResponseEntity<Void> deleteAccount(
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization
    ) {
        memberService.deleteAccount(jwtTokenService.extractMemberId(authorization));
        return ResponseEntity.noContent().build();
    }

    private MemberRecommendationPreferencesResponse toResponse(
            MemberRecommendationPreferencesCommand preferences
    ) {
        return new MemberRecommendationPreferencesResponse(
                preferences.cuisineTypeCodes(),
                preferences.categoryCodes()
        );
    }

    record UpdateProfileRequest(
            @NotBlank @Size(max = 10) String name,
            @Pattern(regexp = "M|F") String gender,
            Integer birthYear
    ) {}

    record UpdateRecommendationPreferencesRequest(
            Set<String> cuisineTypeCodes,
            Set<String> categoryCodes
    ) {}
}
