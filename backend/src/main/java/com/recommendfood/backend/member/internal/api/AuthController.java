package com.recommendfood.backend.member.internal.api;

import org.springframework.web.bind.annotation.RequestAttribute;
import com.recommendfood.backend.common.localization.ContentLanguageResolver;
import com.recommendfood.common.localization.ContentLanguage;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.recommendfood.backend.member.internal.application.AuthSessionService;
import com.recommendfood.backend.member.internal.application.AppleAuthorizationCodeExchanger;
import com.recommendfood.backend.member.internal.application.RefreshTokenService;
import com.recommendfood.backend.member.internal.application.SsoIdentityVerifier;
import com.recommendfood.backend.member.internal.application.SsoCredentials;
import com.recommendfood.backend.member.internal.records.AuthTokenPair;
import com.recommendfood.backend.member.internal.records.AuthSessionResult;
import com.recommendfood.backend.member.internal.records.DeviceSessionInfo;
import com.recommendfood.backend.member.internal.domain.MemberProfile;

/**
 * 검증된 SSO 계정 식별자를 이용한 인증 세션 API.
 *
 * <p>ID Token에 포함될 수 있는 이메일·표시 이름을 별도 회원 필드로 보관하지 않고,
 * 검증한 제공자의 영구 계정 식별자만 로그인 및 가입에 사용한다.</p>
 */
@RestController
@RequestMapping("/api/auth/sso")
class AuthController {

    private final AuthSessionService authSessionService;
    private final RefreshTokenService refreshTokenService;
    private final SsoIdentityVerifier ssoIdentityVerifier;
    private final AppleAuthorizationCodeExchanger appleAuthorizationCodeExchanger;

    AuthController(AuthSessionService authSessionService, RefreshTokenService refreshTokenService,
                   SsoIdentityVerifier ssoIdentityVerifier,
                   AppleAuthorizationCodeExchanger appleAuthorizationCodeExchanger) {
        this.authSessionService = authSessionService;
        this.refreshTokenService = refreshTokenService;
        this.ssoIdentityVerifier = ssoIdentityVerifier;
        this.appleAuthorizationCodeExchanger = appleAuthorizationCodeExchanger;
    }

    /**
     * SSO 로그인 요청을 처리하는 메서드.
     *
     * <p>제공된 SSO 제공자 이름과 로그인 요청 데이터를 기반으로 회원 정보를 조회하거나,
     * 신규 회원이 아닌 경우 로그인 실패 응답을 반환한다. 로그인 성공 시 인증 토큰 쌍을 발급한다.</p>
     *
     * @param provider SSO 제공자 이름
     * @param request ID Token과 디바이스 정보
     * @return 가입 여부, 선택 프로필 정보와 인증 토큰
     */
    @PostMapping("/{provider}/login")
    SsoLoginResponse login(@PathVariable String provider, @Valid @RequestBody SsoLoginRequest request) {
        SsoCredentials credentials = request.credentials(provider);
        var verifiedAccount = ssoIdentityVerifier.verify(provider, credentials);
        Optional<AuthSessionResult> session;
        if ("apple".equals(provider)) {
            // 미가입 확인 단계에서 일회용 authorization code 소비 방지
            if (!authSessionService.isRegistered(provider, verifiedAccount.externalId())) {
                return unregisteredResponse();
            }
            var grant = appleAuthorizationCodeExchanger.exchange(credentials, verifiedAccount);
            session = authSessionService.loginWithAppleCredential(grant, request.device());
        } else {
            session = authSessionService.login(provider, verifiedAccount.externalId(), request.device());
        }
        return session
                .map(authSession -> {
                    MemberProfile member = authSession.member();
                    AuthTokenPair tokens = authSession.tokens();
                    return new SsoLoginResponse(
                        true,
                        member.getGender(),
                        member.getBirthYear(),
                        tokens.accessToken(), tokens.refreshToken(), tokens.accessTokenExpiresIn(), tokens.refreshTokenExpiresIn()
                    );
                })
                .orElseGet(AuthController::unregisteredResponse);
    }

    /**
     * SSO 회원 가입 요청을 처리하는 메서드.
     *
     * <p>제공된 SSO 제공자와 회원 가입 요청 데이터를 기반으로 새로운 회원 정보를 생성하고,
     * 인증 토큰을 발급하여 회원 프로필 정보를 반환한다.</p>
     *
     * @param provider SSO 제공자 이름
     * @param request ID Token, 디바이스 정보와 필수 문서 동의 ID
     * @param language 제시한 필수 문서 언어
     * @return 선택 프로필 정보와 인증 토큰
     */
    @PostMapping("/{provider}/signup")
    SsoProfileResponse signUp(@PathVariable String provider, @Valid @RequestBody SsoSignUpRequest request,
            @RequestAttribute(name = ContentLanguageResolver.REQUEST_ATTRIBUTE, required = false) ContentLanguage language) {
        SsoCredentials credentials = request.credentials(provider);
        var verifiedAccount = ssoIdentityVerifier.verify(provider, credentials);
        AuthSessionResult session;
        if ("apple".equals(provider)) {
            var grant = appleAuthorizationCodeExchanger.exchange(credentials, verifiedAccount);
            session = language == ContentLanguage.JAPANESE
                    ? authSessionService.signUpWithAppleCredential(grant, request.device(), request.requiredConsentDocumentIds(), language)
                    : authSessionService.signUpWithAppleCredential(grant, request.device(), request.requiredConsentDocumentIds());
        } else {
            session = language == ContentLanguage.JAPANESE
                    ? authSessionService.signUp(provider, verifiedAccount, request.device(), request.requiredConsentDocumentIds(), language)
                    : authSessionService.signUp(provider, verifiedAccount, request.device(), request.requiredConsentDocumentIds());
        }
        MemberProfile profile = session.member();
        AuthTokenPair tokens = session.tokens();
        return new SsoProfileResponse(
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

    record SsoLoginRequest(
            @NotBlank @Size(max = 8192) String idToken,
            @Size(max = 2048) String authorizationCode,
            @Size(min = 32, max = 128) String rawNonce,
            @NotBlank @Size(max = 100) String deviceId,
            @NotBlank @Pattern(regexp = "android|ios") String platform
    ) {
        DeviceSessionInfo device() { return new DeviceSessionInfo(deviceId, platform); }

        SsoCredentials credentials(String provider) {
            validateProviderFields(provider, platform, authorizationCode, rawNonce);
            return new SsoCredentials(idToken, authorizationCode, rawNonce);
        }
    }

    record SsoSignUpRequest(
            @NotBlank @Size(max = 8192) String idToken,
            @Size(max = 2048) String authorizationCode,
            @Size(min = 32, max = 128) String rawNonce,
            @NotBlank @Size(max = 100) String deviceId,
            @NotBlank @Pattern(regexp = "android|ios") String platform,
            @NotNull Set<@NotNull UUID> requiredConsentDocumentIds
    ) {
        DeviceSessionInfo device() { return new DeviceSessionInfo(deviceId, platform); }

        SsoCredentials credentials(String provider) {
            validateProviderFields(provider, platform, authorizationCode, rawNonce);
            return new SsoCredentials(idToken, authorizationCode, rawNonce);
        }
    }

    record SsoLoginResponse(
            boolean registered,
            String gender,
            Integer birthYear,
            String accessToken,
            String refreshToken,
            long accessTokenExpiresIn,
            long refreshTokenExpiresIn
    ) {
    }

    record SsoProfileResponse(
            String gender,
            Integer birthYear,
            String accessToken,
            String refreshToken,
            long accessTokenExpiresIn,
            long refreshTokenExpiresIn
    ) {
    }

    record RefreshRequest(@NotBlank String refreshToken) {}

    private static SsoLoginResponse unregisteredResponse() {
        return new SsoLoginResponse(false, null, null, null, null, 0, 0);
    }

    private static void validateProviderFields(
            String provider,
            String platform,
            String authorizationCode,
            String rawNonce
    ) {
        if ("google".equals(provider) && (authorizationCode != null || rawNonce != null)) {
            throw new IllegalArgumentException("Validation failed.");
        }
        if ("apple".equals(provider)
                && (!"ios".equals(platform) || isBlank(authorizationCode) || isBlank(rawNonce))) {
            throw new IllegalArgumentException("Validation failed.");
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
