package com.recommendfood.backend.member.internal.api;

import org.springframework.web.bind.annotation.RequestAttribute;
import com.recommendfood.backend.common.localization.ContentLanguageResolver;
import com.recommendfood.common.localization.ContentLanguage;
import com.recommendfood.backend.member.internal.application.OptionalConsentService;

import java.util.Set;
import java.util.UUID;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.recommendfood.backend.common.JwtTokenService;
import com.recommendfood.backend.member.internal.application.MemberService;
import com.recommendfood.backend.member.HistoryUsageConsentStatus;
import com.recommendfood.backend.member.internal.application.HistoryUsageConsentCommandService;
import com.recommendfood.backend.member.internal.application.HistoryUsageConsentQueryService;
import com.recommendfood.backend.member.internal.domain.MemberProfile;
import com.recommendfood.backend.member.internal.records.MemberProfileCommand;
import com.recommendfood.backend.member.internal.records.MemberProfileResponse;
import com.recommendfood.backend.member.internal.records.MemberRecommendationPreferencesCommand;
import com.recommendfood.backend.member.internal.records.MemberRecommendationPreferencesResponse;
import com.recommendfood.backend.member.internal.records.HistoryUsageConsentCommand;
import com.recommendfood.backend.member.internal.records.HistoryUsageConsentResponse;

@RestController
@RequestMapping("/api/me")
class MemberController {
    private final MemberService memberService;
    private final JwtTokenService jwtTokenService;
    private final HistoryUsageConsentQueryService historyUsageConsentQueryService;
    private final HistoryUsageConsentCommandService historyUsageConsentCommandService;
    private final OptionalConsentService optionalConsentService;

    MemberController(
            MemberService memberService,
            JwtTokenService jwtTokenService,
            HistoryUsageConsentQueryService historyUsageConsentQueryService,
            HistoryUsageConsentCommandService historyUsageConsentCommandService,
            OptionalConsentService optionalConsentService
    ) {
        this.memberService = memberService;
        this.jwtTokenService = jwtTokenService;
        this.historyUsageConsentQueryService = historyUsageConsentQueryService;
        this.historyUsageConsentCommandService = historyUsageConsentCommandService;
        this.optionalConsentService = optionalConsentService;
    }

    /**
     * 회원 프로필 정보를 조회하는 메서드.
     *
     * <p>요청 헤더의 인증 토큰으로 회원 ID를 추출한 후 선택 수집된 성별과 출생 연도를 반환한다.</p>
     *
     * @param authorization 요청 헤더에 포함된 인증 토큰. 회원 식별자를 추출하는 데 사용됩니다.
     * @return 선택 수집된 성별과 출생 연도
     */
    @GetMapping("/profile")
    MemberProfileResponse profile(
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization
    ) {
        MemberProfile member = memberService.getProfile(jwtTokenService.extractMemberId(authorization));
        return new MemberProfileResponse(member.getGender(), member.getBirthYear());
    }

    /**
     * 회원 프로필 정보를 업데이트하는 메서드.
     *
     * @param authorization 인증 토큰 헤더 값. 회원의 식별자를 추출하기 위해 사용됨.
     * @param request 업데이트할 성별과 출생 연도
     * @return 업데이트된 성별과 출생 연도
     */
    @PatchMapping("/profile")
    MemberProfileResponse update(
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @Valid @RequestBody UpdateProfileRequest request
    ) {
        MemberProfile member = memberService.updateProfile(
                jwtTokenService.extractMemberId(authorization),
                new MemberProfileCommand(request.gender(), request.birthYear())
        );
        return new MemberProfileResponse(member.getGender(), member.getBirthYear());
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
     * 설정 화면에 표시할 현재 이력 활용 동의 상태를 조회한다.
     *
     * @param authorization 회원 식별에 사용할 Bearer 인증 헤더
     * @return 현재 정책 버전과 회원의 동의 상태
     */
    @GetMapping("/privacy/history-usage-consent")
    HistoryUsageConsentResponse historyUsageConsent(
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization
    ) {
        UUID memberId = jwtTokenService.extractMemberId(authorization);
        memberService.getProfile(memberId);
        return toResponse(historyUsageConsentQueryService.getConsentStatus(memberId));
    }

    /**
     * 설정 화면에서 선택한 이력 활용 동의 또는 철회 상태를 반영한다.
     *
     * @param authorization 회원 식별에 사용할 Bearer 인증 헤더
     * @param request 변경할 동의 여부와 동의 정책 버전
     * @param language 제시한 문서 언어
     * @return 변경 후 현재 동의 상태
     */
    @PutMapping("/privacy/history-usage-consent")
    HistoryUsageConsentResponse updateHistoryUsageConsent(
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @Valid @RequestBody UpdateHistoryUsageConsentRequest request,
            @RequestAttribute(name = ContentLanguageResolver.REQUEST_ATTRIBUTE, required = false) ContentLanguage language
    ) {
        var memberId = jwtTokenService.extractMemberId(authorization);
        var command = new HistoryUsageConsentCommand(request.consented(), request.policyVersion());
        if (language == ContentLanguage.JAPANESE) {
            optionalConsentService.updateJapaneseHistoryUsage(memberId, command);
            return toResponse(historyUsageConsentQueryService.getConsentStatus(memberId));
        }
        return toResponse(historyUsageConsentCommandService.updateConsent(
                memberId, command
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

    /**
     * 공개 동의 상태를 설정 화면 API 응답으로 변환한다.
     *
     * @param status 변환할 동의 상태
     * @return 설정 화면용 동의 응답
     */
    private HistoryUsageConsentResponse toResponse(HistoryUsageConsentStatus status) {
        return new HistoryUsageConsentResponse(
                status.consented(),
                status.policyVersion(),
                status.currentPolicyVersion(),
                status.agreedAt(),
                status.withdrawnAt(),
                status.updatedAt()
        );
    }

    record UpdateProfileRequest(
            @Pattern(regexp = "M|F") String gender,
            Integer birthYear
    ) {}

    record UpdateRecommendationPreferencesRequest(
            Set<String> cuisineTypeCodes,
            Set<String> categoryCodes
    ) {}

    /**
     * 이력 활용 동의 상태 변경 요청
     *
     * @param consented 변경할 동의 여부
     * @param policyVersion 동의할 현재 정책 버전. 철회할 때는 생략 가능
     */
    record UpdateHistoryUsageConsentRequest(
            @NotNull Boolean consented,
            @Size(max = 50) String policyVersion
    ) {}
}
