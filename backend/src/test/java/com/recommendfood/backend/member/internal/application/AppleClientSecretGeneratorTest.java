package com.recommendfood.backend.member.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.crypto.ECDSAVerifier;
import com.nimbusds.jwt.SignedJWT;
import com.recommendfood.backend.common.SsoProperties;

class AppleClientSecretGeneratorTest {
    private static final Instant NOW = Instant.parse("2026-09-13T00:00:00Z");
    private static KeyPair keyPair;
    private static String privateKeyPem;

    @BeforeAll
    static void createKeyPair() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(new ECGenParameterSpec("secp256r1"));
        keyPair = generator.generateKeyPair();
        privateKeyPem = "-----BEGIN PRIVATE KEY-----\n"
                + Base64.getMimeEncoder(64, new byte[]{'\n'}).encodeToString(keyPair.getPrivate().getEncoded())
                + "\n-----END PRIVATE KEY-----";
    }

    @DisplayName("Apple client secret은 설정값과 5분 만료 시각을 담은 ES256 JWT다")
    @Test
    void generatesSignedClientSecret() throws Exception {
        AppleClientSecretGenerator generator = new AppleClientSecretGenerator(
                "xyz.meochuri.app",
                "TEAM123456",
                "KEY1234567",
                privateKeyPem,
                Clock.fixed(NOW, ZoneOffset.UTC)
        );

        SignedJWT jwt = SignedJWT.parse(generator.generate());

        assertThat(jwt.getHeader().getAlgorithm()).isEqualTo(JWSAlgorithm.ES256);
        assertThat(jwt.getHeader().getKeyID()).isEqualTo("KEY1234567");
        assertThat(jwt.getJWTClaimsSet().getIssuer()).isEqualTo("TEAM123456");
        assertThat(jwt.getJWTClaimsSet().getSubject()).isEqualTo("xyz.meochuri.app");
        assertThat(jwt.getJWTClaimsSet().getAudience()).containsExactly("https://appleid.apple.com");
        assertThat(jwt.getJWTClaimsSet().getIssueTime().toInstant()).isEqualTo(NOW);
        assertThat(jwt.getJWTClaimsSet().getExpirationTime().toInstant()).isEqualTo(NOW.plusSeconds(300));
        assertThat(jwt.verify(new ECDSAVerifier((ECPublicKey) keyPair.getPublic()))).isTrue();
    }

    @DisplayName("환경변수에서 이스케이프된 줄바꿈을 포함한 private key도 처리한다")
    @Test
    void supportsEscapedPemNewlines() {
        AppleClientSecretGenerator generator = new AppleClientSecretGenerator(
                "xyz.meochuri.app",
                "TEAM123456",
                "KEY1234567",
                privateKeyPem.replace("\n", "\\n"),
                Clock.fixed(NOW, ZoneOffset.UTC)
        );

        assertThat(generator.generate()).isNotBlank();
    }

    @DisplayName("운영 생성자는 SSO 설정으로 client secret을 생성한다")
    @Test
    void createsGeneratorFromProperties() throws Exception {
        AppleClientSecretGenerator generator = new AppleClientSecretGenerator(new SsoProperties(
                "google-client",
                "xyz.meochuri.app",
                "TEAM123456",
                "KEY1234567",
                privateKeyPem
        ));

        SignedJWT jwt = SignedJWT.parse(generator.generate());

        assertThat(jwt.getJWTClaimsSet().getSubject()).isEqualTo("xyz.meochuri.app");
    }

    @DisplayName("Apple client secret 필수 설정이 누락되면 생성하지 않는다")
    @Test
    void rejectsMissingConfiguration() {
        AppleClientSecretGenerator generator = new AppleClientSecretGenerator(
                "xyz.meochuri.app",
                "",
                "KEY1234567",
                privateKeyPem,
                Clock.fixed(NOW, ZoneOffset.UTC)
        );

        assertThatThrownBy(generator::generate)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Apple 로그인 서버 설정이 누락되었습니다.");
    }

    @DisplayName("Apple private key가 올바른 PKCS#8 EC key가 아니면 생성하지 않는다")
    @Test
    void rejectsMalformedPrivateKey() {
        AppleClientSecretGenerator generator = new AppleClientSecretGenerator(
                "xyz.meochuri.app",
                "TEAM123456",
                "KEY1234567",
                "not-a-private-key",
                Clock.fixed(NOW, ZoneOffset.UTC)
        );

        assertThatThrownBy(generator::generate)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Apple 로그인 서버 설정이 올바르지 않습니다.")
                .hasCauseInstanceOf(IllegalArgumentException.class);
    }
}
