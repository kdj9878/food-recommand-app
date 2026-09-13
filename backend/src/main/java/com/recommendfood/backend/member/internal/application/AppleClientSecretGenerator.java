package com.recommendfood.backend.member.internal.application;

import static com.recommendfood.common.utils.TextUtils.isBlank;

import java.security.KeyFactory;
import java.security.interfaces.ECPrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.recommendfood.backend.common.SsoProperties;

/** Apple token API의 client authentication에 사용할 단기 ES256 JWT 생성기. */
@Component
class AppleClientSecretGenerator {
    private static final String AUDIENCE = "https://appleid.apple.com";
    private static final Duration VALIDITY = Duration.ofMinutes(5);

    private final String clientId;
    private final String teamId;
    private final String keyId;
    private final String privateKey;
    private final Clock clock;

    @Autowired
    AppleClientSecretGenerator(SsoProperties properties) {
        this(
                properties.appleClientId(),
                properties.appleTeamId(),
                properties.appleKeyId(),
                properties.applePrivateKey(),
                Clock.systemUTC()
        );
    }

    AppleClientSecretGenerator(
            String clientId,
            String teamId,
            String keyId,
            String privateKey,
            Clock clock
    ) {
        this.clientId = clientId;
        this.teamId = teamId;
        this.keyId = keyId;
        this.privateKey = privateKey;
        this.clock = clock;
    }

    /**
     * Apple 설정으로 서명한 client secret을 생성한다.
     *
     * @return 현재 시각부터 5분 동안 유효한 ES256 JWT
     * @throws IllegalStateException 필수 설정이나 private key가 올바르지 않은 경우
     */
    String generate() {
        if (isBlank(clientId) || isBlank(teamId) || isBlank(keyId) || isBlank(privateKey)) {
            throw new IllegalStateException("Apple 로그인 서버 설정이 누락되었습니다.");
        }

        try {
            Instant issuedAt = clock.instant();
            JWTClaimsSet claims = new JWTClaimsSet.Builder()
                    .issuer(teamId)
                    .issueTime(Date.from(issuedAt))
                    .expirationTime(Date.from(issuedAt.plus(VALIDITY)))
                    .audience(AUDIENCE)
                    .subject(clientId)
                    .build();
            SignedJWT clientSecret = new SignedJWT(
                    new JWSHeader.Builder(JWSAlgorithm.ES256).keyID(keyId).build(),
                    claims
            );
            clientSecret.sign(new ECDSASigner(parsePrivateKey(privateKey)));
            return clientSecret.serialize();
        } catch (Exception exception) {
            throw new IllegalStateException("Apple 로그인 서버 설정이 올바르지 않습니다.", exception);
        }
    }

    private ECPrivateKey parsePrivateKey(String pem) throws Exception {
        String normalized = pem.replace("\\n", "\n")
                .replace("-----BEGIN PRIVATE KEY-----", "")
                .replace("-----END PRIVATE KEY-----", "")
                .replaceAll("\\s", "");
        byte[] encoded = Base64.getDecoder().decode(normalized);
        return (ECPrivateKey) KeyFactory.getInstance("EC")
                .generatePrivate(new PKCS8EncodedKeySpec(encoded));
    }
}
