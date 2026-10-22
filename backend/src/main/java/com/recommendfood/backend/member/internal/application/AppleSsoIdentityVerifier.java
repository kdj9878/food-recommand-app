package com.recommendfood.backend.member.internal.application;

import static com.recommendfood.common.utils.TextUtils.isBlank;

import java.net.MalformedURLException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.Date;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.jwk.source.JWKSourceBuilder;
import com.nimbusds.jose.proc.BadJOSEException;
import com.nimbusds.jose.proc.JWSVerificationKeySelector;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.proc.DefaultJWTProcessor;
import com.recommendfood.backend.common.ApiAuthenticationException;
import com.recommendfood.backend.common.ExternalServiceUnavailableException;
import com.recommendfood.backend.common.SsoProperties;
import com.recommendfood.backend.member.internal.records.SsoAccount;

/** Apple ID Token의 서명과 인증 claim을 검증하는 구성 요소. */
@Component
class AppleSsoIdentityVerifier implements SsoProviderIdentityVerifier {
    private static final String APPLE = "apple";
    private static final String ISSUER = "https://appleid.apple.com";
    private static final URI APPLE_JWK_URI = URI.create("https://appleid.apple.com/auth/keys");

    private final String clientId;
    private final DefaultJWTProcessor<SecurityContext> jwtProcessor;
    private final Clock clock;

    @Autowired
    AppleSsoIdentityVerifier(SsoProperties properties) throws MalformedURLException {
        this(
                properties.appleClientId(),
                JWKSourceBuilder.<SecurityContext>create(APPLE_JWK_URI.toURL())
                        .retrying(true)
                        .build(),
                Clock.systemUTC()
        );
    }

    AppleSsoIdentityVerifier(String clientId, JWKSource<SecurityContext> jwkSource, Clock clock) {
        this.clientId = clientId;
        this.clock = clock;
        this.jwtProcessor = new DefaultJWTProcessor<>();
        this.jwtProcessor.setJWSKeySelector(new JWSVerificationKeySelector<>(JWSAlgorithm.RS256, jwkSource));
        this.jwtProcessor.setJWTClaimsSetVerifier((claims, context) -> {
            // 주입된 Clock을 사용하는 validateClaims에서 모든 필수 claim 검증
        });
    }

    @Override
    public String provider() {
        return APPLE;
    }

    /**
     * Apple ID Token의 서명, issuer, audience, 만료, subject와 nonce를 검증한다.
     *
     * @param credentials Apple 인증 결과와 해시 전 nonce
     * @return 검증된 Apple subject
     * @throws ApiAuthenticationException 토큰이나 nonce가 유효하지 않은 경우
     */
    @Override
    public SsoAccount verify(SsoCredentials credentials) {
        if (isBlank(clientId) || isBlank(credentials.rawNonce())) {
            throw invalidToken();
        }
        try {
            JWTClaimsSet claims = jwtProcessor.process(credentials.idToken(), null);
            validateClaims(claims, credentials.rawNonce());
            return new SsoAccount(claims.getSubject());
        } catch (BadJOSEException | java.text.ParseException | IllegalArgumentException exception) {
            throw invalidToken();
        } catch (JOSEException exception) {
            throw new ExternalServiceUnavailableException("Apple 로그인 서비스에 연결할 수 없습니다.");
        }
    }

    private void validateClaims(JWTClaimsSet claims, String rawNonce) throws java.text.ParseException {
        Date expiration = claims.getExpirationTime();
        if (!ISSUER.equals(claims.getIssuer())
                || !claims.getAudience().contains(clientId)
                || expiration == null
                || !expiration.toInstant().isAfter(clock.instant())
                || isBlank(claims.getSubject())
                || !nonceMatches(claims.getStringClaim("nonce"), rawNonce)) {
            throw invalidToken();
        }
    }

    private boolean nonceMatches(String tokenNonce, String rawNonce) {
        if (isBlank(tokenNonce)) {
            return false;
        }
        byte[] expected = sha256(rawNonce);
        byte[] actual = tokenNonce.getBytes(StandardCharsets.US_ASCII);
        return MessageDigest.isEqual(expected, actual);
    }

    private byte[] sha256(String rawNonce) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(rawNonce.getBytes(StandardCharsets.UTF_8));
            return java.util.Base64.getUrlEncoder().withoutPadding().encode(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256을 사용할 수 없습니다.", exception);
        }
    }

    private ApiAuthenticationException invalidToken() {
        return new ApiAuthenticationException("SSO ID Token이 올바르지 않습니다.");
    }
}
