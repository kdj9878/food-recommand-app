package com.recommendfood.backend.member.internal.application;

import static com.recommendfood.common.utils.TextUtils.isBlank;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.List;

import org.springframework.stereotype.Component;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import com.google.api.client.googleapis.javanet.GoogleNetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import com.recommendfood.backend.common.ApiAuthenticationException;
import com.recommendfood.backend.common.SsoProperties;
import com.recommendfood.backend.member.internal.records.SsoAccount;

/**
 * Google SSO ID Token을 검증하고, 검증된 정보를 기반으로 {@link SsoAccount} 객체를 생성하는 클래스.
 * <p>
 * 이 클래스는 Google SSO를 통해 발행된 ID Token을 검증하여, 해당 토큰이 유효한지 확인하고
 * 계정 정보를 추출하는 역할을 한다. ID Token의 유효성을 검사하며, 이메일 검증과 토큰의 필요한
 * 필드값들을 확인한다.
 * </p>
 * <p>
 * 인증 실패 또는 유효하지 않은 토큰에 대해서는 {@link ApiAuthenticationException} 예외를 발생시킨다.
 * </p>
 */
@Component
class GoogleSsoIdentityVerifier implements SsoIdentityVerifier {
    private static final String GOOGLE = "google";
    private final GoogleIdTokenVerifier verifier;

    GoogleSsoIdentityVerifier(SsoProperties properties) throws GeneralSecurityException, IOException {
        verifier = new GoogleIdTokenVerifier.Builder(
                GoogleNetHttpTransport.newTrustedTransport(), GsonFactory.getDefaultInstance())
                .setAudience(List.of(properties.googleClientId()))
                .build();
    }

    /**
     * 주어진 SSO 제공자와 ID Token을 검증한 후 유효한 계정 정보를 반환한다.
     * <p>
     * 이 메서드는 Google SSO ID Token만 처리하며, 유효하지 않거나 지원되지 않는
     * SSO 제공자인 경우 예외를 발생시킨다. 검증 과정에서 토큰이 유효하지 않거나
     * 필수값이 누락된 경우에도 예외를 발생시킨다.
     * </p>
     *
     * @param provider SSO 제공자의 이름 (예: "google")
     * @param idToken 인증을 위해 제공된 SSO ID Token
     * @return 검증된 정보를 포함하는 {@link SsoAccount} 객체
     * @throws ApiAuthenticationException 유효하지 않은 SSO 제공자거나 ID Token이 유효하지 않을 때 발생
     */
    @Override
    public SsoAccount verify(String provider, String idToken) {
        if (!GOOGLE.equals(provider)) {
            throw new ApiAuthenticationException("지원하지 않는 SSO 제공자입니다.");
        }
        try {
            GoogleIdToken token = verifier.verify(idToken);
            if (token == null) throw invalidToken();
            GoogleIdToken.Payload payload = token.getPayload();
            String subject = payload.getSubject();
            String email = payload.getEmail();
            if (isBlank(subject)
                    || isBlank(email)
                    || !Boolean.TRUE.equals(payload.getEmailVerified())) {
                throw invalidToken();
            }
            Object name = payload.get("name");
            return new SsoAccount(subject, email, name instanceof String value ? value : null);
        } catch (GeneralSecurityException | IOException | IllegalArgumentException exception) {
            throw invalidToken();
        }
    }

    /**
     * 유효하지 않은 SSO ID Token에 대한 예외를 생성하여 반환한다.
     * <p>
     * 이 메서드는 SSO ID Token이 검증 실패하거나 필수값이 누락된 경우 호출되어
     * {@link ApiAuthenticationException} 예외를 반환한다. 반환된 예외는 호출 메서드에서
     * 인증 실패로 이어지는 흐름을 처리하는 데 사용된다.
     * </p>
     *
     * @return {@link ApiAuthenticationException} - "SSO ID Token이 올바르지 않습니다." 메시지를 포함한 예외 객체
     */
    private ApiAuthenticationException invalidToken() {
        return new ApiAuthenticationException("SSO ID Token이 올바르지 않습니다.");
    }
}
