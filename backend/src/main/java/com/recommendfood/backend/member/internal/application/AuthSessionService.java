package com.recommendfood.backend.member.internal.application;

import com.recommendfood.common.localization.ContentLanguage;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.recommendfood.backend.member.internal.records.AuthSessionResult;
import com.recommendfood.backend.member.internal.records.DeviceSessionInfo;
import com.recommendfood.backend.member.internal.records.SsoAccount;
import lombok.RequiredArgsConstructor;

/**
 * 인증 세션 관리를 담당하는 서비스 클래스.
 * <p>
 * 이 클래스는 회원 로그인 및 회원가입을 처리하며, 사용자의 디바이스 세션 정보를 기반으로
 * 리프레시 토큰을 발급한다. 주요 기능으로는 로그인 작업과 회원가입 작업이 포함된다.
 * <p>
 * 이 서비스는 {@code AuthService}와 {@code RefreshTokenService}를 이용해 인증 및 세션 관리를 수행한다.
 * <p>
 * 비즈니스 로직이 포함된 메서드는 트랜잭션 단위로 처리된다.
 */
@Service
@RequiredArgsConstructor
public class AuthSessionService {
    private final AuthService authService;
    private final RefreshTokenService refreshTokenService;
    private final RequiredConsentService requiredConsentService;
    private final AppleCredentialService appleCredentialService;

    /**
     * 서비스 토큰을 발급하지 않고 활성 SSO 회원의 등록 여부를 확인한다.
     *
     * @param provider SSO 제공자 코드
     * @param externalId 검증된 제공자 계정 식별자
     * @return 로그인 가능한 활성 회원의 존재 여부
     */
    @Transactional(readOnly = true)
    public boolean isRegistered(String provider, String externalId) {
        return authService.findMember(provider, externalId).isPresent();
    }

    /**
     * 사용자의 로그인 처리를 수행하는 메서드.
     * <p>
     * 주어진 SSO 제공자 및 외부 계정 ID를 사용하여 회원 정보를 조회한 후,
     * 조회된 회원 정보를 기반으로 인증 세션 결과를 생성하고 반환한다.
     * 디바이스 세션 정보를 고려하여 새로운 리프레시 토큰도 발급한다.
     *
     * @param provider SSO 제공자의 이름 (예: "google", "facebook").
     * @param externalId SSO 제공자가 제공하는 외부 계정 ID.
     * @param device 사용자 디바이스의 식별 정보 및 플랫폼 정보를 포함하는 객체.
     * @return 조회된 회원 정보와 발급된 인증 토큰 쌍을 포함한 {@link AuthSessionResult}.
     *         회원 정보가 존재하지 않거나 비활성 상태인 경우 빈 {@link Optional}을 반환.
     */
    @Transactional
    public Optional<AuthSessionResult> login(String provider, String externalId, DeviceSessionInfo device) {
        return authService.findMember(provider, externalId)
                .map(member -> new AuthSessionResult(member, refreshTokenService.issue(member, device)));
    }

    /**
     * 검증과 code 교환이 끝난 Apple 계정으로 로그인하고 최신 refresh token을 저장한다.
     *
     * @param grant 검증된 Apple 계정과 refresh token
     * @param device 사용자 디바이스 정보
     * @return 활성 회원이 존재하면 credential이 갱신된 인증 세션
     */
    @Transactional
    public Optional<AuthSessionResult> loginWithAppleCredential(
            AppleAuthorizationGrant grant,
            DeviceSessionInfo device
    ) {
        return authService.findMember("apple", grant.account().externalId())
                .map(member -> {
                    appleCredentialService.store(member, grant.refreshToken());
                    return new AuthSessionResult(member, refreshTokenService.issue(member, device));
                });
    }

    /**
     * 새로운 사용자를 회원가입 처리하는 메서드.
     * <p>
     * 주어진 SSO 제공자와 계정 식별자를 사용하여 회원 프로필을 생성하거나
     * 기존 비활성화된 프로필을 재활성화한다. 디바이스 세션 정보를 기반으로 인증 세션 결과와
     * 리프레시 토큰을 생성하여 반환한다.
     *
     * @param provider SSO 제공자의 이름 (예: "google", "facebook").
     * @param account 검증된 SSO 외부 계정 식별자.
     * @param device 사용자 디바이스의 식별 정보 및 플랫폼 정보를 포함하는 객체.
     * @param requiredConsentDocumentIds 회원이 확인하거나 동의한 현재 필수 문서 ID 집합
     * @return 신규 생성되거나 재활성화된 회원 정보와 발급된 인증 토큰 쌍을 포함한 {@link AuthSessionResult}.
     */
    @Transactional
    public AuthSessionResult signUp(
            String provider,
            SsoAccount account,
            DeviceSessionInfo device,
            Set<UUID> requiredConsentDocumentIds
    ) {
        var member = authService.signUp(provider, account);
        requiredConsentService.recordRequiredDecisions(member, requiredConsentDocumentIds);
        return new AuthSessionResult(member, refreshTokenService.issue(member, device));
    }

    /**
     * 선택 언어의 필수 전문을 확인하고 회원·동의·세션을 같은 트랜잭션으로 생성한다.
     * @param provider SSO 제공자
     * @param account 검증한 SSO 계정
     * @param device 설치 기기 정보
     * @param requiredConsentDocumentIds 확인한 현재 필수 정책 ID
     * @param language 제시한 문서 언어
     * @return 생성한 회원과 세션
     * @throws com.recommendfood.backend.common.localization.ContentLanguageUnavailableException 일본어 전문이 없는 경우
     */
    @Transactional
    public AuthSessionResult signUp(String provider, SsoAccount account, DeviceSessionInfo device,
                                   Set<UUID> requiredConsentDocumentIds, ContentLanguage language) {
        var member = authService.signUp(provider, account);
        requiredConsentService.recordRequiredDecisions(member, requiredConsentDocumentIds, language);
        return new AuthSessionResult(member, refreshTokenService.issue(member, device));
    }

    /**
     * Apple 회원 생성, 필수 동의, credential 저장과 자체 세션 발급을 함께 처리한다.
     *
     * @param grant 검증된 Apple 계정과 refresh token
     * @param device 사용자 디바이스 정보
     * @param requiredConsentDocumentIds 회원이 확인하거나 동의한 현재 필수 문서 ID 집합
     * @return 생성된 Apple 회원의 인증 세션
     */
    @Transactional
    public AuthSessionResult signUpWithAppleCredential(
            AppleAuthorizationGrant grant,
            DeviceSessionInfo device,
            Set<UUID> requiredConsentDocumentIds
    ) {
        var member = authService.signUp("apple", grant.account());
        requiredConsentService.recordRequiredDecisions(member, requiredConsentDocumentIds);
        appleCredentialService.store(member, grant.refreshToken());
        return new AuthSessionResult(member, refreshTokenService.issue(member, device));
    }

    /**
     * Apple 회원 생성과 제시 언어의 필수 동의·credential·세션을 원자적으로 저장한다.
     * @param grant 검증한 Apple 계정과 refresh token
     * @param device 설치 기기 정보
     * @param requiredConsentDocumentIds 확인한 현재 필수 정책 ID
     * @param language 제시한 문서 언어
     * @return 생성한 Apple 회원과 세션
     * @throws com.recommendfood.backend.common.localization.ContentLanguageUnavailableException 일본어 전문이 없는 경우
     */
    @Transactional
    public AuthSessionResult signUpWithAppleCredential(AppleAuthorizationGrant grant, DeviceSessionInfo device,
                                                      Set<UUID> requiredConsentDocumentIds, ContentLanguage language) {
        var member = authService.signUp("apple", grant.account());
        requiredConsentService.recordRequiredDecisions(member, requiredConsentDocumentIds, language);
        appleCredentialService.store(member, grant.refreshToken());
        return new AuthSessionResult(member, refreshTokenService.issue(member, device));
    }
}
