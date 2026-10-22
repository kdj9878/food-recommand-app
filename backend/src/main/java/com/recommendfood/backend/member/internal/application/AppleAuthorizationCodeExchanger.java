package com.recommendfood.backend.member.internal.application;

import org.springframework.stereotype.Service;
import lombok.extern.slf4j.Slf4j;

import com.recommendfood.backend.common.ApiAuthenticationException;
import com.recommendfood.backend.common.ExternalServiceUnavailableException;
import com.recommendfood.backend.member.internal.records.SsoAccount;

/** Apple authorization code 교환 결과를 최초 ID Token 계정과 대조하는 서비스. */
@Service
@Slf4j
public class AppleAuthorizationCodeExchanger {
    private final AppleTokenClient tokenClient;
    private final AppleSsoIdentityVerifier identityVerifier;

    AppleAuthorizationCodeExchanger(
            AppleTokenClient tokenClient,
            AppleSsoIdentityVerifier identityVerifier
    ) {
        this.tokenClient = tokenClient;
        this.identityVerifier = identityVerifier;
    }

    /**
     * authorization code를 교환하고 교환 응답의 ID Token이 최초 계정과 같은지 검증한다.
     *
     * @param credentials 앱이 전달한 Apple credential
     * @param initiallyVerifiedAccount 최초 ID Token에서 검증한 계정
     * @return 동일 계정임이 확인된 grant와 refresh token
     * @throws ApiAuthenticationException 교환된 ID Token의 계정이 최초 계정과 다른 경우
     */
    public AppleAuthorizationGrant exchange(
            SsoCredentials credentials,
            SsoAccount initiallyVerifiedAccount
    ) {
        AppleTokenClient.AppleTokenResponse tokens = tokenClient.exchange(credentials.authorizationCode());
        SsoAccount exchangedAccount;
        try {
            exchangedAccount = identityVerifier.verify(new SsoCredentials(
                    tokens.idToken(), null, credentials.rawNonce()
            ));
        } catch (ApiAuthenticationException | ExternalServiceUnavailableException exception) {
            // 같은 requestId의 검증 사유와 교환 후 토큰의 실패 단계 연결
            log.warn("Apple authentication failed. stage=exchanged_id_token_validation");
            throw exception;
        }
        if (!initiallyVerifiedAccount.equals(exchangedAccount)) {
            log.warn("Apple authentication failed. stage=account_match, reason=subject_mismatch");
            throw new ApiAuthenticationException("Apple 인증 정보가 만료되었습니다. 다시 로그인해 주세요.");
        }
        return new AppleAuthorizationGrant(exchangedAccount, tokens.refreshToken());
    }
}
