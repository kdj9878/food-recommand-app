package com.recommendfood.common.security;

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
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.crypto.ECDSAVerifier;
import com.nimbusds.jwt.SignedJWT;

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
                + Base64.getMimeEncoder(64, new byte[]{'\n'})
                        .encodeToString(keyPair.getPrivate().getEncoded())
                + "\n-----END PRIVATE KEY-----";
    }

    @DisplayName("Apple client secret은 설정값과 5분 만료 시각을 담은 ES256 JWT다")
    @Test
    void generatesSignedClientSecret() throws Exception {
        AppleClientSecretGenerator generator = generator(privateKeyPem, "TEAM123456");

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
        AppleClientSecretGenerator generator = generator(
                privateKeyPem.replace("\n", "\\n"),
                "TEAM123456"
        );

        assertThat(generator.generate()).isNotBlank();
    }

    @DisplayName("기본 생성자는 UTC 현재 시각으로 client secret을 생성한다")
    @Test
    void usesUtcClockByDefault() {
        AppleClientSecretGenerator generator = new AppleClientSecretGenerator(
                "xyz.meochuri.app",
                "TEAM123456",
                "KEY1234567",
                privateKeyPem
        );

        assertThat(generator.generate()).isNotBlank();
    }

    @DisplayName("필수 설정이 누락되면 client secret을 생성하지 않는다")
    @ParameterizedTest(name = "{0}")
    @MethodSource("missingConfigurations")
    void rejectsMissingConfiguration(
            String description,
            String clientId,
            String teamId,
            String keyId,
            String privateKey
    ) {
        AppleClientSecretGenerator generator = new AppleClientSecretGenerator(
                clientId,
                teamId,
                keyId,
                privateKey,
                Clock.fixed(NOW, ZoneOffset.UTC)
        );

        assertThatThrownBy(generator::generate)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Apple client secret 설정이 누락되었습니다.");
    }

    private static Stream<Arguments> missingConfigurations() {
        return Stream.of(
                Arguments.of("client ID 누락", "", "TEAM123456", "KEY1234567", privateKeyPem),
                Arguments.of("team ID 누락", "xyz.meochuri.app", "", "KEY1234567", privateKeyPem),
                Arguments.of("key ID 누락", "xyz.meochuri.app", "TEAM123456", "", privateKeyPem),
                Arguments.of("private key 누락", "xyz.meochuri.app", "TEAM123456", "KEY1234567", "")
        );
    }

    @DisplayName("private key가 올바른 PKCS#8 EC key가 아니면 생성하지 않는다")
    @Test
    void rejectsMalformedPrivateKey() {
        AppleClientSecretGenerator generator = generator("not-a-private-key", "TEAM123456");

        assertThatThrownBy(generator::generate)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Apple client secret 설정이 올바르지 않습니다.")
                .hasCauseInstanceOf(IllegalArgumentException.class);
    }

    private AppleClientSecretGenerator generator(String privateKey, String teamId) {
        return new AppleClientSecretGenerator(
                "xyz.meochuri.app",
                teamId,
                "KEY1234567",
                privateKey,
                Clock.fixed(NOW, ZoneOffset.UTC)
        );
    }
}
