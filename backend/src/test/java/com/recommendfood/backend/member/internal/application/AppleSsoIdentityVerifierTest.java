package com.recommendfood.backend.member.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Date;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.KeySourceException;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.recommendfood.backend.common.ApiAuthenticationException;
import com.recommendfood.backend.common.ExternalServiceUnavailableException;
import com.recommendfood.backend.common.SsoProperties;

@ExtendWith(OutputCaptureExtension.class)
class AppleSsoIdentityVerifierTest {
    private static final Instant NOW = Instant.parse("2026-09-07T00:00:00Z");
    private static final String CLIENT_ID = "xyz.meochuri.app.dev";
    private static final String RAW_NONCE = "0123456789abcdef0123456789abcdef";

    private RSAKey rsaKey;
    private AppleSsoIdentityVerifier verifier;

    @BeforeEach
    void setUp() throws Exception {
        rsaKey = new RSAKeyGenerator(2048).keyID("apple-key").generate();
        JWKSet jwkSet = new JWKSet(rsaKey.toPublicJWK());
        verifier = new AppleSsoIdentityVerifier(
                CLIENT_ID,
                (selector, context) -> selector.select(jwkSet),
                Clock.fixed(NOW, ZoneOffset.UTC)
        );
    }

    @DisplayName("운영 생성자는 Apple client ID로 검증기를 구성한다")
    @Test
    void createsVerifierFromProperties() throws Exception {
        var productionVerifier = new AppleSsoIdentityVerifier(
                new SsoProperties("google-client", CLIENT_ID, "", "", "")
        );

        assertThat(productionVerifier.provider()).isEqualTo("apple");
    }

    @DisplayName("유효한 Apple ID Token은 subject를 계정 식별자로 사용한다")
    @Test
    void verifiesAppleSubject() throws Exception {
        String idToken = token("apple-subject", CLIENT_ID, hash(RAW_NONCE), NOW.plusSeconds(300));

        var account = verifier.verify(new SsoCredentials(idToken, "authorization-code", RAW_NONCE));

        assertThat(account.externalId()).isEqualTo("apple-subject");
    }

    @DisplayName("Apple ID Token의 audience가 Bundle ID와 다르면 거부한다")
    @Test
    void rejectsWrongAudience(CapturedOutput output) throws Exception {
        String idToken = token("apple-subject", "wrong-client", hash(RAW_NONCE), NOW.plusSeconds(300));

        assertInvalid(idToken, RAW_NONCE);
        assertThat(output.getOut()).contains("reason=audience_mismatch")
                .doesNotContain(idToken, RAW_NONCE, "wrong-client", "apple-subject");
    }

    @DisplayName("Apple ID Token의 nonce가 raw nonce 해시와 다르면 거부한다")
    @Test
    void rejectsMismatchedNonce(CapturedOutput output) throws Exception {
        String idToken = token("apple-subject", CLIENT_ID, hash("different-nonce"), NOW.plusSeconds(300));

        assertInvalid(idToken, RAW_NONCE);
        assertThat(output.getOut()).contains("reason=nonce_mismatch").doesNotContain(idToken, RAW_NONCE);
    }

    @DisplayName("만료된 Apple ID Token은 거부한다")
    @Test
    void rejectsExpiredToken(CapturedOutput output) throws Exception {
        String idToken = token("apple-subject", CLIENT_ID, hash(RAW_NONCE), NOW.minusSeconds(1));

        assertInvalid(idToken, RAW_NONCE);
        assertThat(output.getOut()).contains("reason=token_expired");
    }

    @Test
    void rejectsTokenAtExpirationBoundary(CapturedOutput output) throws Exception {
        assertInvalid(token("apple-subject", CLIENT_ID, hash(RAW_NONCE), NOW), RAW_NONCE);
        assertThat(output.getOut()).contains("reason=token_expired");
    }

    @Test
    void rejectsMalformedTokenWithoutLoggingInput(CapturedOutput output) {
        assertInvalid("private-malformed-token", RAW_NONCE);
        assertThat(output.getOut()).contains("reason=signature_or_token_format_invalid")
                .doesNotContain("private-malformed-token", RAW_NONCE);
    }

    @DisplayName("만료 시각이 없는 Apple ID Token은 거부한다")
    @Test
    void rejectsTokenWithoutExpiration() throws Exception {
        String idToken = token("apple-subject", CLIENT_ID, hash(RAW_NONCE), null);

        assertInvalid(idToken, RAW_NONCE);
    }

    @DisplayName("서명이 변조된 Apple ID Token은 거부한다")
    @Test
    void rejectsTokenWithInvalidSignature() throws Exception {
        String idToken = token("apple-subject", CLIENT_ID, hash(RAW_NONCE), NOW.plusSeconds(300));
        String[] parts = idToken.split("\\.");
        byte[] signature = Base64.getUrlDecoder().decode(parts[2]);
        signature[0] ^= 1;
        String tamperedToken = parts[0] + "." + parts[1] + "."
                + Base64.getUrlEncoder().withoutPadding().encodeToString(signature);

        assertInvalid(tamperedToken, RAW_NONCE);
    }

    @DisplayName("Apple client ID가 설정되지 않으면 인증을 거부한다")
    @Test
    void rejectsMissingClientId() throws Exception {
        AppleSsoIdentityVerifier missingClientVerifier = new AppleSsoIdentityVerifier(
                "",
                (selector, context) -> selector.select(new JWKSet(rsaKey.toPublicJWK())),
                Clock.fixed(NOW, ZoneOffset.UTC)
        );
        String idToken = token("apple-subject", CLIENT_ID, hash(RAW_NONCE), NOW.plusSeconds(300));

        assertThatThrownBy(() -> missingClientVerifier.verify(
                new SsoCredentials(idToken, "authorization-code", RAW_NONCE)
        ))
                .isInstanceOf(ApiAuthenticationException.class)
                .hasMessage("SSO ID Token이 올바르지 않습니다.");
    }

    @DisplayName("raw nonce가 없으면 Apple 인증을 거부한다")
    @Test
    void rejectsMissingRawNonce() throws Exception {
        String idToken = token("apple-subject", CLIENT_ID, hash(RAW_NONCE), NOW.plusSeconds(300));

        assertInvalid(idToken, null);
    }

    @DisplayName("Apple ID Token의 issuer가 다르면 거부한다")
    @Test
    void rejectsWrongIssuer() throws Exception {
        String idToken = token(
                "wrong-issuer",
                "apple-subject",
                CLIENT_ID,
                hash(RAW_NONCE),
                NOW.plusSeconds(300)
        );

        assertInvalid(idToken, RAW_NONCE);
    }

    @DisplayName("Apple ID Token에 subject가 없으면 거부한다")
    @Test
    void rejectsMissingSubject() throws Exception {
        String idToken = token(null, CLIENT_ID, hash(RAW_NONCE), NOW.plusSeconds(300));

        assertInvalid(idToken, RAW_NONCE);
    }

    @DisplayName("Apple ID Token에 nonce가 없으면 거부한다")
    @Test
    void rejectsMissingTokenNonce() throws Exception {
        String idToken = token("apple-subject", CLIENT_ID, null, NOW.plusSeconds(300));

        assertInvalid(idToken, RAW_NONCE);
    }

    @DisplayName("Apple 공개키 조회 장애는 재시도 가능한 외부 서비스 오류로 구분한다")
    @Test
    void reportsJwkLookupFailureAsServiceUnavailable() throws Exception {
        String idToken = token("apple-subject", CLIENT_ID, hash(RAW_NONCE), NOW.plusSeconds(300));
        AppleSsoIdentityVerifier unavailableVerifier = new AppleSsoIdentityVerifier(
                CLIENT_ID,
                (selector, context) -> {
                    throw new KeySourceException("temporary failure");
                },
                Clock.fixed(NOW, ZoneOffset.UTC)
        );

        assertThatThrownBy(() -> unavailableVerifier.verify(
                new SsoCredentials(idToken, "authorization-code", RAW_NONCE)
        ))
                .isInstanceOf(ExternalServiceUnavailableException.class)
                .hasMessage("Apple 로그인 서비스에 연결할 수 없습니다.");
    }

    private String token(String subject, String audience, String nonce, Instant expiresAt) throws Exception {
        return token("https://appleid.apple.com", subject, audience, nonce, expiresAt);
    }

    private String token(
            String issuer,
            String subject,
            String audience,
            String nonce,
            Instant expiresAt
    ) throws Exception {
        JWTClaimsSet.Builder claimsBuilder = new JWTClaimsSet.Builder()
                .issuer(issuer)
                .audience(audience)
                .subject(subject)
                .claim("nonce", nonce);
        if (expiresAt != null) {
            claimsBuilder.expirationTime(Date.from(expiresAt));
        }
        JWTClaimsSet claims = claimsBuilder.build();
        SignedJWT jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(rsaKey.getKeyID()).build(),
                claims
        );
        jwt.sign(new RSASSASigner(rsaKey));
        return jwt.serialize();
    }

    private String hash(String value) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256")
                .digest(value.getBytes(StandardCharsets.UTF_8));
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
    }

    private void assertInvalid(String idToken, String rawNonce) {
        assertThatThrownBy(() -> verifier.verify(
                new SsoCredentials(idToken, "authorization-code", rawNonce)
        ))
                .isInstanceOf(ApiAuthenticationException.class)
                .hasMessage("SSO ID Token이 올바르지 않습니다.");
    }
}
