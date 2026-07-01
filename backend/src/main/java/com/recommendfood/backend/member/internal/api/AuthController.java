package com.recommendfood.backend.member.internal.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.recommendfood.backend.common.JwtTokenService;
import com.recommendfood.backend.member.MemberProfileResponse;
import com.recommendfood.backend.member.internal.application.AuthService;
import com.recommendfood.backend.member.internal.application.MemberProfileCommand;
import com.recommendfood.backend.member.internal.application.MemberService;
import com.recommendfood.backend.member.internal.domain.MemberProfile;

/**
 * AuthController는 SSO(Single Sign-On)를 사용하여 사용자 인증, 회원 가입 및 탈퇴와 관련된
 * API를 제공하는 컨트롤러야.
 *
 * <p>
 * 이 컨트롤러는 외부 OAuth2 제공자(provider)와 통합하여 사용자를 인증하거나 등록하며,
 * 회원 정보 삭제를 처리해. 각 메서드는 요청 처리 후 적절한 응답을 반환해.
 * </p>
 *
 * <p>
 * 기본적으로 `/api/auth/sso`를 URI 경로로 사용하여 요청을 처리 </p>
 *
 * 주요 기능:
 * <ul>
 *     <li>SSO 로그인 처리</li>
 *     <li>SSO 회원 가입 처리</li>
 *     <li>사용자 계정 탈퇴 처리</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/auth/sso")
class AuthController {

    private final AuthService authService;
    private final MemberService memberService;
    private final JwtTokenService jwtTokenService;

    AuthController(AuthService authService, MemberService memberService, JwtTokenService jwtTokenService) {
        this.authService = authService;
        this.memberService = memberService;
        this.jwtTokenService = jwtTokenService;
    }

    /**
     * SSO 로그인 요청을 처리하는 메서드.
     *
     * <p>제공된 SSO 제공자 이름과 외부 계정 식별자를 기반으로 회원 정보를 조회한다.
     * 기존 회원일 경우 회원 정보를 반환하며, 신규 회원일 경우 등록되지 않았음을 나타낸다.</p>
     *
     * @param provider SSO 제공자 이름 (예: google, facebook 등).
     * @param request  SSO 로그인 요청 데이터. 외부 계정 정보(식별자, 이메일, 표시 이름)를 포함한다.
     * @return {@code SsoLoginResponse} 객체. 회원이 등록되어 있으면 회원 정보(이름, 성별, 출생연도)와
     *         액세스 토큰을 포함하며, 등록되어 있지 않으면 {@code registered} 값이 false인 응답을 반환.
     */
    @PostMapping("/{provider}/login")
    SsoLoginResponse login(@PathVariable String provider, @Valid @RequestBody SsoLoginRequest request) {
        return authService.findMember(provider, request.externalId())
                .map(member -> new SsoLoginResponse(
                        true,
                        member.getName(),
                        member.getGender(),
                        member.getBirthYear(),
                        jwtTokenService.issueAccessToken(member.getId())
                ))
                .orElseGet(() -> new SsoLoginResponse(false, null, null, null, null));
    }

    /**
     * SSO 회원가입 요청을 처리하는 메서드.
     *
     * <p>제공된 SSO 제공자 정보와 회원 가입 요청 데이터를 사용해
     * 새로운 회원을 등록하거나 기존 회원 정보를 업데이트한다.</p>
     *
     * @param provider SSO 제공자 이름 (예: google, facebook 등).
     * @param request 회원가입 요청 데이터.
     *                SSO 계정 정보(외부 ID, 이메일, 표시 이름)와 추가 회원 정보(이름, 성별, 출생연도)를 포함.
     *
     * @return {@code SsoProfileResponse} 객체.
     *         저장된 회원 정보(이름, 성별, 출생연도)와 발급된 액세스 토큰을 반환.
     */
    @PostMapping("/{provider}/signup")
    SsoProfileResponse signUp(@PathVariable String provider, @Valid @RequestBody SsoSignUpRequest request) {
        MemberProfile profile = authService.signUp(
                provider,
                request.toSsoAccount(),
                new MemberProfileCommand(
                        request.name(),
                        request.gender(),
                        request.birthYear()
                )
        );
        return new SsoProfileResponse(
                profile.getName(),
                profile.getGender(),
                profile.getBirthYear(),
                jwtTokenService.issueAccessToken(profile.getId())
        );
    }

    /**
     * 회원 계정을 삭제하는 메서드.
     *
     * <p>제공된 SSO 제공자 이름과 외부 ID를 사용하여 해당 사용자의 계정을 삭제한다.
     * 계정 삭제 과정에서는 관련된 모든 연관 데이터(예: 사용자가 좋아요를 표시한 음식)가 함께 제거된다.</p>
     *
     * @param provider SSO 제공자 이름 (예: google, facebook 등).
     * @param request 계정 삭제 요청 데이터. 외부 ID, 이메일, 표시 이름 및 ID 토큰을 포함한다.
     * @return {@code ResponseEntity<Void>} 객체. 요청이 성공적으로 처리된 경우 204 No Content 상태를 반환한다.
     */
    @DeleteMapping("/{provider}/me")
    ResponseEntity<Void> deleteAccount(@PathVariable String provider, @Valid @RequestBody SsoDeleteRequest request) {
        memberService.deleteAccount(provider, request.externalId());
        return ResponseEntity.noContent().build();
    }

    record SsoLoginRequest(
            @NotBlank String externalId,
            @NotBlank String email,
            String displayName,
            String idToken
    ) implements SsoAccountRequest {
    }

    record SsoSignUpRequest(
            @NotBlank String externalId,
            @NotBlank String email,
            String displayName,
            String idToken,
            @NotBlank @Size(max = 10) String name,
            @Pattern(regexp = "M|F") String gender,
            Integer birthYear
    ) implements SsoAccountRequest {
    }

    record SsoDeleteRequest(
            @NotBlank String externalId,
            @NotBlank String email,
            String displayName,
            String idToken
    ) implements SsoAccountRequest {
    }

    record SsoLoginResponse(
            boolean registered,
            String name,
            String gender,
            Integer birthYear,
            String accessToken
    ) {
    }

    record SsoProfileResponse(
            String name,
            String gender,
            Integer birthYear,
            String accessToken
    ) {
    }
}
