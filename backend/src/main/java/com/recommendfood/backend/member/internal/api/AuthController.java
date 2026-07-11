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

import com.recommendfood.backend.member.internal.application.AuthSessionService;
import com.recommendfood.backend.member.internal.application.RefreshTokenService;
import com.recommendfood.backend.member.internal.records.AuthTokenPair;
import com.recommendfood.backend.member.internal.records.DeviceSessionInfo;
import com.recommendfood.backend.member.internal.records.MemberProfileCommand;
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

    private final AuthSessionService authSessionService;
    private final MemberService memberService;
    private final RefreshTokenService refreshTokenService;

    AuthController(AuthSessionService authSessionService, MemberService memberService, RefreshTokenService refreshTokenService) {
        this.authSessionService = authSessionService;
        this.memberService = memberService;
        this.refreshTokenService = refreshTokenService;
    }

    /**
     * SSO 로그인 요청을 처리하는 메서드.
     *
     * <p>제공된 SSO 제공자 이름과 로그인 요청 데이터를 기반으로 회원 정보를 조회하거나,
     * 신규 회원이 아닌 경우 로그인 실패 응답을 반환한다. 로그인 성공 시 인증 토큰 쌍을 발급한다.</p>
     *
     * @param provider SSO 제공자 이름 (예: google, facebook 등).
     * @param request 로그인 요청 데이터. 외부 계정 ID, 이메일, 디스플레이 이름, ID 토큰 및 디바이스 정보를 포함한다.
     * @return {@code SsoLoginResponse} 객체. 회원 등록 여부, 회원 이름, 성별, 출생 연도,
     *         액세스 토큰, 리프레시 토큰 및 토큰 유효시간을 포함한다.
     */
    @PostMapping("/{provider}/login")
    SsoLoginResponse login(@PathVariable String provider, @Valid @RequestBody SsoLoginRequest request) {
        return authSessionService.login(provider, request.externalId(), request.device())
                .map(session -> {
                    MemberProfile member = session.member();
                    AuthTokenPair tokens = session.tokens();
                    return new SsoLoginResponse(
                        true,
                        member.getName(),
                        member.getGender(),
                        member.getBirthYear(),
                        tokens.accessToken(), tokens.refreshToken(), tokens.accessTokenExpiresIn(), tokens.refreshTokenExpiresIn()
                    );
                })
                .orElseGet(() -> new SsoLoginResponse(false, null, null, null, null, null, 0, 0));
    }

    /**
     * SSO 회원 가입 요청을 처리하는 메서드.
     *
     * <p>제공된 SSO 제공자와 회원 가입 요청 데이터를 기반으로 새로운 회원 정보를 생성하고,
     * 인증 토큰을 발급하여 회원 프로필 정보를 반환한다.</p>
     *
     * @param provider SSO 제공자 이름 (예: google, facebook 등).
     * @param request 회원 가입 요청 데이터. 외부 계정 ID, 이메일, 표시 이름, ID 토큰, 이름, 성별, 출생 연도 및 디바이스 정보를 포함한다.
     * @return {@code SsoProfileResponse} 객체. 회원 이름, 성별, 출생 연도, 액세스 토큰, 리프레시 토큰,
     *         액세스 토큰 유효 시간, 리프레시 토큰 유효 시간을 포함한다.
     */
    @PostMapping("/{provider}/signup")
    SsoProfileResponse signUp(@PathVariable String provider, @Valid @RequestBody SsoSignUpRequest request) {
        var session = authSessionService.signUp(
                provider,
                request.toSsoAccount(),
                new MemberProfileCommand(
                        request.name(),
                        request.gender(),
                        request.birthYear()
                ),
                request.device()
        );
        MemberProfile profile = session.member();
        AuthTokenPair tokens = session.tokens();
        return new SsoProfileResponse(
                profile.getName(),
                profile.getGender(),
                profile.getBirthYear(),
                tokens.accessToken(), tokens.refreshToken(), tokens.accessTokenExpiresIn(), tokens.refreshTokenExpiresIn()
        );
    }

    /**
     * 리프레시 토큰을 갱신하여 새로운 인증 토큰 쌍을 발급하는 메서드.
     *
     * <p>제공된 리프레시 토큰을 검증하여 액세스 토큰과 새로운 리프레시 토큰을 생성한다.
     * 리프레시 토큰이 유효하지 않거나 만료된 경우 예외를 반환한다.</p>
     *
     * @param request {@code RefreshRequest} 객체로, 리프레시 토큰을 포함한다.
     * @return {@code AuthTokenPair} 객체로, 새로 발급된 액세스 토큰, 리프레시 토큰,
     *         액세스 토큰 유효시간, 리프레시 토큰 유효시간을 포함한다.
     */
    @PostMapping("/token/refresh")
    AuthTokenPair refresh(@Valid @RequestBody RefreshRequest request) {
        return refreshTokenService.rotate(request.refreshToken());
    }

    /**
     * 사용자 로그아웃을 처리하는 메서드.
     *
     * <p>제공된 리프레시 토큰을 폐기하여 더 이상 사용할 수 없도록 설정한다.
     * 로그아웃 후에는 204 No Content 상태를 반환한다.</p>
     *
     * @param request 로그아웃 요청 데이터로, 폐기할 리프레시 토큰을 포함한다.
     * @return {@code ResponseEntity<Void>} 객체로, 성공 시 204 No Content 상태를 반환한다.
     */
    @PostMapping("/logout")
    ResponseEntity<Void> logout(@Valid @RequestBody RefreshRequest request) {
        refreshTokenService.revoke(request.refreshToken());
        return ResponseEntity.noContent().build();
    }

    /**
     * 사용자의 계정을 삭제하는 메서드.
     *
     * <p>제공된 SSO 제공자 이름과 계정 삭제 요청 데이터(외부 계정 ID)를 기반으로
     * 해당 사용자의 계정을 시스템에서 삭제한다. 삭제 후 204 No Content 상태를 반환한다.</p>
     *
     * @param provider SSO 제공자 이름 (예: google, facebook 등).
     * @param request 계정 삭제 요청 데이터를 포함하는 객체.
     *                외부 계정 ID, 이메일, 표시 이름, ID 토큰을 포함한다.
     * @return {@code ResponseEntity<Void>} 객체로, 성공 시 204 No Content 상태를 반환한다.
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
            String idToken,
            @NotBlank @Size(max = 100) String deviceId,
            @NotBlank @Pattern(regexp = "android|ios") String platform
    ) implements SsoAccountRequest {
        DeviceSessionInfo device() { return new DeviceSessionInfo(deviceId, platform); }
    }

    record SsoSignUpRequest(
            @NotBlank String externalId,
            @NotBlank String email,
            String displayName,
            String idToken,
            @NotBlank @Size(max = 10) String name,
            @Pattern(regexp = "M|F") String gender,
            Integer birthYear,
            @NotBlank @Size(max = 100) String deviceId,
            @NotBlank @Pattern(regexp = "android|ios") String platform
    ) implements SsoAccountRequest {
        DeviceSessionInfo device() { return new DeviceSessionInfo(deviceId, platform); }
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
            String accessToken,
            String refreshToken,
            long accessTokenExpiresIn,
            long refreshTokenExpiresIn
    ) {
    }

    record SsoProfileResponse(
            String name,
            String gender,
            Integer birthYear,
            String accessToken,
            String refreshToken,
            long accessTokenExpiresIn,
            long refreshTokenExpiresIn
    ) {
    }

    record RefreshRequest(@NotBlank String refreshToken) {}
}
