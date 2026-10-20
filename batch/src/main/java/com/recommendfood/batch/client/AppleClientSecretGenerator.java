package com.recommendfood.batch.client;

import java.security.KeyFactory;
import java.security.interfaces.ECPrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;

import org.springframework.stereotype.Component;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.recommendfood.batch.config.AppleTokenRevocationProperties;

/** Apple token 철회 API 인증에 사용할 단기 ES256 client secret 생성기. */
@Component
public class AppleClientSecretGenerator {
    private static final String AUDIENCE = "https://appleid.apple.com";
    private static final Duration VALIDITY = Duration.ofMinutes(5);

    private final AppleTokenRevocationProperties properties;
    private final Clock clock;

    /** 설정된 Apple 자격 증명과 UTC 시계를 사용하는 생성기를 만든다. */
    public AppleClientSecretGenerator(AppleTokenRevocationProperties properties) {
        this(properties, Clock.systemUTC());
    }

    AppleClientSecretGenerator(AppleTokenRevocationProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * Apple 설정으로 서명한 client secret을 생성한다.
     *
     * @return 현재 시각부터 5분 동안 유효한 ES256 JWT
     */
    public String generate() {
        if (isBlank(properties.clientId()) || isBlank(properties.teamId())
                || isBlank(properties.keyId()) || isBlank(properties.privateKey())) {
            throw new IllegalStateException("Apple token 철회 서버 설정이 누락되었습니다.");
        }

        try {
            Instant issuedAt = clock.instant();
            JWTClaimsSet claims = new JWTClaimsSet.Builder()
                    .issuer(properties.teamId())
                    .issueTime(Date.from(issuedAt))
                    .expirationTime(Date.from(issuedAt.plus(VALIDITY)))
                    .audience(AUDIENCE)
                    .subject(properties.clientId())
                    .build();
            SignedJWT clientSecret = new SignedJWT(
                    new JWSHeader.Builder(JWSAlgorithm.ES256)
                            .keyID(properties.keyId())
                            .build(),
                    claims
            );
            clientSecret.sign(new ECDSASigner(parsePrivateKey(properties.privateKey())));
            return clientSecret.serialize();
        } catch (Exception exception) {
            throw new IllegalStateException("Apple token 철회 서버 설정이 올바르지 않습니다.", exception);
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

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
