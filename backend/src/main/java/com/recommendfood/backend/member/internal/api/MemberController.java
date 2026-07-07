package com.recommendfood.backend.member.internal.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Set;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.recommendfood.backend.member.internal.application.MemberService;
import com.recommendfood.backend.member.internal.domain.MemberProfile;
import com.recommendfood.backend.member.internal.records.MemberProfileCommand;
import com.recommendfood.backend.member.internal.records.MemberProfileResponse;
import com.recommendfood.backend.member.internal.records.MemberRecommendationPreferencesCommand;
import com.recommendfood.backend.member.internal.records.MemberRecommendationPreferencesResponse;

@RestController
@RequestMapping("/api/me/profile")
class MemberController {

    private final MemberService memberService;

    MemberController(MemberService memberService) {
        this.memberService = memberService;
    }

    /**
     * 회원 프로필 정보를 업데이트하는 메서드.
     * <p>
     * 전달된 요청 데이터를 기반으로 회원 이름, 성별, 출생 연도를 수정한다.
     *
     * @param request 프로필 업데이트를 위한 요청 객체.
     *                이름, 성별, 출생 연도 정보를 포함해야 한다.
     * @return {@code MemberProfileResponse} 업데이트된 회원 프로필 정보를 반환.
     */
    @PatchMapping
    MemberProfileResponse update(@Valid @RequestBody UpdateProfileRequest request) {
        MemberProfile memberProfile = memberService.updateProfile(
                request.provider(),
                request.externalId(),
                new MemberProfileCommand(request.name(), request.gender(), request.birthYear())
        );
        return new MemberProfileResponse(
                memberProfile.getName(),
                memberProfile.getGender(),
                memberProfile.getBirthYear()
        );
    }

    /**
     * 회원 추천 선호도를 조회하는 메서드.
     * <p>
     * 지정된 제공자와 외부 ID를 기준으로 회원의 추천 요리 유형 및 카테고리 선호도를 조회한다.
     *
     * @param request 회원 추천 선호도 조회를 위한 요청 객체.
     *                제공자, 외부 ID, 이메일, 표시 이름, ID 토큰 정보를 포함해야 한다.
     * @return {@code MemberRecommendationPreferencesResponse} 조회된 회원 추천 선호도 정보를 반환.
     */
    @PostMapping("/recommendation-preferences")
    MemberRecommendationPreferencesResponse recommendationPreferences(
            @Valid @RequestBody RecommendationPreferencesLookupRequest request
    ) {
        MemberRecommendationPreferencesCommand preferences = memberService.getRecommendationPreferences(
                request.provider(),
                request.externalId()
        );
        return toRecommendationPreferencesResponse(preferences);
    }

    /**
     * 회원의 추천 선호도를 업데이트하는 메서드.
     * <p>
     * 제공자 정보와 외부 ID를 기준으로 회원의 추천 요리 유형 및 카테고리 선호도를 갱신한다.
     *
     * @param request 추천 선호도를 업데이트하기 위한 요청 객체.
     *                제공자, 외부 ID, 요리 유형 코드, 카테고리 코드 정보를 포함해야 한다.
     * @return {@code MemberRecommendationPreferencesResponse} 업데이트된 회원 추천 선호도 정보를 반환.
     */
    @PatchMapping("/recommendation-preferences")
    MemberRecommendationPreferencesResponse updateRecommendationPreferences(
            @Valid @RequestBody UpdateRecommendationPreferencesRequest request
    ) {
        MemberRecommendationPreferencesCommand preferences = memberService.updateRecommendationPreferences(
                request.provider(),
                request.externalId(),
                new MemberRecommendationPreferencesCommand(request.cuisineTypeCodes(), request.categoryCodes())
        );
        return toRecommendationPreferencesResponse(preferences);
    }

    /**
     * {@code MemberRecommendationPreferencesCommand}를 {@code MemberRecommendationPreferencesResponse}로 변환하는 메서드.
     * <p>
     * 전달된 추천 선호도 명령 객체를 기반으로 추천 요리 유형 코드와 카테고리 코드를 포함한
     * 추천 선호도 응답 객체를 생성하여 반환한다.
     *
     * @param preferences 추천 선호도 데이터를 담고 있는 명령 객체.
     *                    요리 유형 코드와 카테고리 코드를 포함해야 한다.
     * @return {@code MemberRecommendationPreferencesResponse} 변환된 추천 선호도 응답 객체를 반환.
     */
    private MemberRecommendationPreferencesResponse toRecommendationPreferencesResponse(
            MemberRecommendationPreferencesCommand preferences
    ) {
        return new MemberRecommendationPreferencesResponse(
                preferences.cuisineTypeCodes(),
                preferences.categoryCodes()
        );
    }

    record UpdateProfileRequest(
            @NotBlank String provider,
            @NotBlank String externalId,
            @NotBlank String email,
            String displayName,
            String idToken,
            @NotBlank @Size(max = 10) String name,
            @Pattern(regexp = "M|F") String gender,
            Integer birthYear
    ) implements SsoAccountRequest {
    }

    record RecommendationPreferencesLookupRequest(
            @NotBlank String provider,
            @NotBlank String externalId,
            @NotBlank String email,
            String displayName,
            String idToken
    ) implements SsoAccountRequest {
    }

    record UpdateRecommendationPreferencesRequest(
            @NotBlank String provider,
            @NotBlank String externalId,
            @NotBlank String email,
            String displayName,
            String idToken,
            Set<String> cuisineTypeCodes,
            Set<String> categoryCodes
    ) implements SsoAccountRequest {
    }
}
