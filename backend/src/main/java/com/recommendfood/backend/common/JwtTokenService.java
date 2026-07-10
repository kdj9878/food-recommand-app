package com.recommendfood.backend.common;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.extern.slf4j.Slf4j;

/**
 * JWT 토큰 생성 및 검증을 수행하는 서비스 클래스.
 * <p>
 * 이 클래스는 사용자 인증을 위해 JWT(JSON Web Token)를 생성하고,
 * 발급된 토큰이 유효한지 확인하는 기능을 제공한다.
 * </p>
 */
@Slf4j
@Service
public class JwtTokenService {

    private static final String HMAC_SHA256 = "HmacSHA256";
    private static final String BEARER_PREFIX = "Bearer ";

    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final byte[] secret;
    private final long accessTokenExpireTimeMillis;

    @Autowired
    public JwtTokenService(
            ObjectMapper objectMapper,
            @Value("${app.auth.jwt-secret}") String secret,
            @Value("${app.auth.access-token-expire-time}") long accessTokenExpireTimeMillis
    ) {
        this(objectMapper, Clock.systemUTC(), secret, accessTokenExpireTimeMillis);
    }

    JwtTokenService(ObjectMapper objectMapper, Clock clock, String secret, long accessTokenExpireTimeMillis) {
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
        this.accessTokenExpireTimeMillis = accessTokenExpireTimeMillis;
    }

    /**
     * 사용자 ID를 기반으로 JWT 액세스 토큰을 생성하는 메서드.
     *
     * <p>토큰에는 헤더와 페이로드가 포함되며, 페이로드에는 사용자 ID와 토큰의 만료 시간이 포함된다.
     * 생성된 토큰은 HMAC-SHA256 알고리즘으로 서명되어 반환된다.</p>
     *
     * @param memberId 토큰을 발급받을 사용자의 고유 ID.
     * @return 발급된 JWT 액세스 토큰 문자열.
     * @throws IllegalStateException JWT 토큰 생성 또는 서명 과정에서 오류가 발생한 경우.
     */
    public String issueAccessToken(UUID memberId) {
        try {
            String header = encodeJson(Map.of("alg", "HS256", "typ", "JWT"));
            String payload = encodeJson(Map.of(
                    "sub", memberId.toString(),
                    "exp", Instant.now(clock).plusMillis(accessTokenExpireTimeMillis).getEpochSecond()
            ));
            String unsignedToken = header + "." + payload;
            return unsignedToken + "." + sign(unsignedToken);
        } catch (Exception exception) {
            log.error("Failed to issue JWT access token. memberId={}", memberId, exception);
            throw new IllegalStateException("JWT 토큰을 발급할 수 없습니다.", exception);
        }
    }

    /**
     * 주어진 인증 헤더에서 회원 ID를 추출하는 메서드.
     *
     * <p>인증 헤더에 포함된 JWT 토큰을 검증한 후, 포함된 클레임에서 회원 ID를 추출한다.
     * 인증 토큰이 없거나, 올바르지 않거나, 만료된 경우 예외를 발생시킨다.</p>
     *
     * @param authorizationHeader 클라이언트 요청 헤더에 포함된 인증 토큰 (Bearer 토큰 형식).
     * @return 인증 토큰에서 추출한 회원 ID.
     * @throws IllegalArgumentException 인증 토큰이 없거나, 형식이 올바르지 않거나, 서명이 유효하지 않거나,
     *                                  만료되었거나, 회원 정보가 포함되지 않은 경우 발생.
     */
    public UUID extractMemberId(String authorizationHeader) {
        if (authorizationHeader == null || !authorizationHeader.startsWith(BEARER_PREFIX)) {
            throw invalidToken("missing_or_invalid_authorization_header", "인증 토큰이 없습니다.");
        }

        String token = authorizationHeader.substring(BEARER_PREFIX.length());
        String[] parts = token.split("\\.");
        if (parts.length != 3) {
            throw invalidToken("invalid_token_format", "인증 토큰 형식이 올바르지 않습니다.");
        }

        String unsignedToken = parts[0] + "." + parts[1];
        if (!constantTimeEquals(sign(unsignedToken), parts[2])) {
            throw invalidToken("invalid_signature", "인증 토큰 서명이 올바르지 않습니다.");
        }

        Map<String, Object> claims = decodeJson(parts[1]);
        Object expiresAt = claims.get("exp");
        if (!(expiresAt instanceof Number number) || number.longValue() < Instant.now(clock).getEpochSecond()) {
            throw invalidToken("expired_or_invalid_expiration", "인증 토큰이 만료되었습니다.");
        }

        Object subject = claims.get("sub");
        if (!(subject instanceof String memberId)) {
            throw invalidToken("missing_subject", "인증 토큰에 회원 정보가 없습니다.");
        }

        try {
            return UUID.fromString(memberId);
        } catch (IllegalArgumentException exception) {
            throw invalidToken("invalid_subject", "인증 토큰의 회원 정보가 올바르지 않습니다.");
        }
    }

    /**
     * 주어진 Map 데이터를 JSON으로 직렬화한 후, Base64 URL로 인코딩하여 반환하는 메서드.
     *
     * <p>입력된 Map 객체를 JSON 문자열로 변환한 뒤, Base64 URL 형식으로 인코딩하여 문자열을 생성한다.
     * 직렬화 또는 인코딩 중 오류가 발생할 경우 예외를 던진다.</p>
     *
     * @param value JSON으로 직렬화할 데이터를 포함한 Map 객체.
     * @return Base64 URL로 인코딩된 JSON 문자열.
     * @throws Exception 직렬화 또는 Base64 URL 인코딩 중 오류가 발생한 경우.
     */
    private String encodeJson(Map<String, ?> value) throws Exception {
        return base64UrlEncode(objectMapper.writeValueAsBytes(value));
    }

    /**
     * 주어진 Base64 URL로 인코딩된 JSON 문자열을 디코딩하여 Map 형태로 변환하는 메서드.
     *
     * <p>입력된 문자열을 Base64 URL 디코딩한 후, JSON으로 파싱하여 Map 타입의 객체로 반환한다.
     * 디코딩 과정에서 오류가 발생하면 예외를 발생시킨다.</p>
     *
     * @param value Base64 URL로 인코딩된 JSON 문자열.
     * @return 디코딩된 JSON 데이터를 포함하는 Map 객체.
     * @throws IllegalArgumentException 디코딩 또는 JSON 파싱 중 오류가 발생한 경우.
     */
    private Map<String, Object> decodeJson(String value) {
        try {
            byte[] decoded = Base64.getUrlDecoder().decode(value);
            return objectMapper.readValue(decoded, new TypeReference<>() {});
        } catch (Exception exception) {
            log.warn("JWT authentication failed. reason=unreadable_payload");
            throw new IllegalArgumentException("인증 토큰 내용을 읽을 수 없습니다.");
        }
    }

    /**
     * 주어진 데이터를 HMAC-SHA256 알고리즘으로 서명하여 Base64 URL로 인코딩된 문자열을 반환하는 메서드.
     *
     * <p>이 메서드는 입력된 문자열 데이터를 비밀 키와 HMAC-SHA256 알고리즘을 사용하여 서명한 뒤,
     * 결과를 Base64 URL 형식으로 인코딩하여 반환한다.</p>
     *
     * @param value 서명할 대상 데이터 문자열.
     * @return HMAC-SHA256 알고리즘으로 서명된 Base64 URL로 인코딩된 문자열.
     * @throws IllegalStateException 서명 과정에서 문제가 발생할 경우.
     */
    private String sign(String value) {
        try {
            Mac mac = Mac.getInstance(HMAC_SHA256);
            mac.init(new SecretKeySpec(secret, HMAC_SHA256));
            return base64UrlEncode(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            log.error("Failed to sign JWT token.", exception);
            throw new IllegalStateException("JWT 토큰 서명을 생성할 수 없습니다.", exception);
        }
    }

    /**
     * JWT 인증 실패 시 IllegalArgumentException을 생성하는 메서드.
     *
     * <p>주어진 이유와 메시지를 로그로 남기고, 해당 정보를 포함한 예외를 반환한다.</p>
     *
     * @param reason JWT 인증 실패의 이유를 나타내는 문자열.
     * @param message 예외와 함께 제공할 설명 메시지.
     * @return 주어진 메시지를 포함한 IllegalArgumentException 객체.
     */
    private IllegalArgumentException invalidToken(String reason, String message) {
        log.warn("JWT authentication failed. reason={}", reason);
        return new IllegalArgumentException(message);
    }

    /**
     * 주어진 바이트 배열을 Base64 URL 형식으로 인코딩하여 반환하는 메서드.
     *
     * <p>입력된 데이터를 Base64 URL 형식으로 변환한 뒤, 패딩 없는 문자열로 반환한다.</p>
     *
     * @param value Base64 URL로 인코딩할 바이트 배열.
     * @return Base64 URL로 인코딩된 문자열.
     */
    private String base64UrlEncode(byte[] value) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value);
    }

    /**
     * 두 문자열을 비교하여 상수가 시간 내에 동일 여부를 확인하는 메서드.
     *
     * <p>두 문자열을 바이트 배열로 변환한 뒤, 시간에 독립적인 비교를 수행하여 동일성을 확인한다.
     * 비교 과정에서 문자열 길이에 따른 시간 차이를 제거하여 보안 취약점을 방지한다.</p>
     *
     * @param expected 비교 대상의 첫 번째 문자열.
     * @param actual 비교 대상의 두 번째 문자열.
     * @return 두 문자열이 동일하면 {@code true}, 그렇지 않으면 {@code false}.
     */
    private boolean constantTimeEquals(String expected, String actual) {
        return java.security.MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                actual.getBytes(StandardCharsets.UTF_8)
        );
    }
}
