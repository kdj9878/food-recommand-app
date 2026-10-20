package com.recommendfood.batch.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.crypto.ECDSAVerifier;
import com.nimbusds.jwt.SignedJWT;
import com.recommendfood.batch.config.AppleTokenRevocationProperties;

class AppleClientSecretGeneratorTest {
    private static final Instant NOW = Instant.parse("2026-10-20T00:00:00Z");
    private static KeyPair keyPair;
    private static String privateKeyPem;

    @BeforeAll
    static void createKeyPair() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(new ECGenParameterSpec("secp256r1"));
        keyPair = generator.generateKeyPair();
        privateKeyPem = "-----BEGIN PRIVATE KEY-----\n"
                + Base64.getMimeEncoder(64, new byte[]{'\n'})
                        .encodeToString(keyPair.getPrivate().getEncoded())
                + "\n-----END PRIVATE KEY-----";
    }

    @DisplayName("Batch용 Apple client secret은 5분 동안 유효한 ES256 JWT다")
    @Test
    void generatesSignedClientSecret() throws Exception {
        var generator = new AppleClientSecretGenerator(
                properties(privateKeyPem, "TEAM123456"),
                Clock.fixed(NOW, ZoneOffset.UTC)
        );

        SignedJWT jwt = SignedJWT.parse(generator.generate());

        assertThat(jwt.getHeader().getAlgorithm()).isEqualTo(JWSAlgorithm.ES256);
        assertThat(jwt.getHeader().getKeyID()).isEqualTo("KEY1234567");
        assertThat(jwt.getJWTClaimsSet().getIssuer()).isEqualTo("TEAM123456");
        assertThat(jwt.getJWTClaimsSet().getSubject()).isEqualTo("xyz.meochuri.app");
        assertThat(jwt.getJWTClaimsSet().getExpirationTime().toInstant())
                .isEqualTo(NOW.plusSeconds(300));
        assertThat(jwt.verify(new ECDSAVerifier((ECPublicKey) keyPair.getPublic()))).isTrue();
    }

    @DisplayName("환경변수의 이스케이프된 PEM 줄바꿈을 처리한다")
    @Test
    void supportsEscapedPemNewlines() {
        var generator = new AppleClientSecretGenerator(
                properties(privateKeyPem.replace("\n", "\\n"), "TEAM123456"),
                Clock.fixed(NOW, ZoneOffset.UTC)
        );

        assertThat(generator.generate()).isNotBlank();
    }

    @DisplayName("Apple 철회 자격 증명이 누락되거나 잘못되면 client secret을 생성하지 않는다")
    @Test
    void rejectsInvalidConfiguration() {
        var missing = new AppleClientSecretGenerator(
                properties(privateKeyPem, ""),
                Clock.fixed(NOW, ZoneOffset.UTC)
        );
        var malformed = new AppleClientSecretGenerator(
                properties("not-a-private-key", "TEAM123456"),
                Clock.fixed(NOW, ZoneOffset.UTC)
        );

        assertThatThrownBy(missing::generate)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Apple token 철회 서버 설정이 누락되었습니다.");
        assertThatThrownBy(malformed::generate)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Apple token 철회 서버 설정이 올바르지 않습니다.");
    }

    private AppleTokenRevocationProperties properties(String privateKey, String teamId) {
        return new AppleTokenRevocationProperties(
                true,
                "0 * * * * *",
                20,
                10,
                Duration.ofMinutes(1),
                Duration.ofHours(6),
                "xyz.meochuri.app",
                teamId,
                "KEY1234567",
                privateKey,
                "v1=" + Base64.getEncoder().encodeToString(new byte[32])
        );
    }
}
