package com.recommendfood.backend.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.Duration;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class JwtTokenServiceTest {

    private static final UUID MEMBER_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final Instant NOW = Instant.parse("2026-07-10T00:00:00Z");

    private final JwtTokenService jwtTokenService = new JwtTokenService(
            new ObjectMapper(),
            Clock.fixed(NOW, ZoneOffset.UTC),
            "test-secret",
            60_000
    );

    @DisplayName("발급한 액세스 토큰에서 회원 ID를 추출한다")
    @Test
    void extractMemberIdFromIssuedAccessToken() {
        String token = jwtTokenService.issueAccessToken(MEMBER_ID);

        UUID result = jwtTokenService.extractMemberId("Bearer " + token);

        assertThat(result).isEqualTo(MEMBER_ID);
    }

    @DisplayName("public 생성자로 만든 서비스도 액세스 토큰을 발급한다")
    @Test
    void issueAccessTokenWithPublicConstructor() {
        JwtTokenService service = new JwtTokenService(
                new ObjectMapper(),
                Clock.fixed(NOW, ZoneOffset.UTC),
                new AuthProperties("test-secret", Duration.ofMinutes(1), Duration.ofDays(30))
        );

        String token = service.issueAccessToken(MEMBER_ID);

        assertThat(service.extractMemberId("Bearer " + token)).isEqualTo(MEMBER_ID);
    }

    @DisplayName("토큰 발급 중 직렬화에 실패하면 예외가 발생한다")
    @Test
    void issueAccessTokenThrowsExceptionWhenSerializationFails() throws Exception {
        ObjectMapper objectMapper = mock(ObjectMapper.class);
        when(objectMapper.writeValueAsBytes(any())).thenThrow(new IllegalStateException("serialize failed"));
        JwtTokenService service = new JwtTokenService(
                objectMapper,
                Clock.fixed(NOW, ZoneOffset.UTC),
                "test-secret",
                60_000
        );

        assertThatThrownBy(() -> service.issueAccessToken(MEMBER_ID))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("JWT 토큰을 발급할 수 없습니다.");
    }

    @DisplayName("Bearer 인증 헤더가 없으면 예외가 발생한다")
    @Test
    void extractMemberIdThrowsExceptionWhenAuthorizationHeaderIsMissing() {
        assertThatThrownBy(() -> jwtTokenService.extractMemberId(null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("인증 토큰이 없습니다.");
    }

    @DisplayName("Bearer 형식이 아니면 예외가 발생한다")
    @Test
    void extractMemberIdThrowsExceptionWhenAuthorizationHeaderHasNoBearerPrefix() {
        assertThatThrownBy(() -> jwtTokenService.extractMemberId("Basic token"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("인증 토큰이 없습니다.");
    }

    @DisplayName("토큰 형식이 올바르지 않으면 예외가 발생한다")
    @Test
    void extractMemberIdThrowsExceptionWhenTokenFormatIsInvalid() {
        assertThatThrownBy(() -> jwtTokenService.extractMemberId("Bearer invalid-token"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("인증 토큰 형식이 올바르지 않습니다.");
    }

    @DisplayName("서명이 변조되면 예외가 발생한다")
    @Test
    void extractMemberIdThrowsExceptionWhenSignatureIsInvalid() {
        String token = jwtTokenService.issueAccessToken(MEMBER_ID);
        String[] parts = token.split("\\.");
        String tamperedToken = parts[0] + "." + parts[1] + ".invalid";

        assertThatThrownBy(() -> jwtTokenService.extractMemberId("Bearer " + tamperedToken))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("인증 토큰 서명이 올바르지 않습니다.");
    }

    @DisplayName("토큰이 만료되면 예외가 발생한다")
    @Test
    void extractMemberIdThrowsExceptionWhenTokenIsExpired() {
        JwtTokenService expiredTokenService = new JwtTokenService(
                new ObjectMapper(),
                Clock.fixed(NOW, ZoneOffset.UTC),
                "test-secret",
                -1_000
        );
        String token = expiredTokenService.issueAccessToken(MEMBER_ID);

        assertThatThrownBy(() -> jwtTokenService.extractMemberId("Bearer " + token))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("인증 토큰이 만료되었습니다.");
    }

    @DisplayName("토큰 만료 시간이 숫자가 아니면 예외가 발생한다")
    @Test
    void extractMemberIdThrowsExceptionWhenExpirationIsNotNumber() throws Exception {
        String token = tokenWithPayload("{\"sub\":\"" + MEMBER_ID + "\",\"exp\":\"not-number\"}");

        assertThatThrownBy(() -> jwtTokenService.extractMemberId("Bearer " + token))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("인증 토큰이 만료되었습니다.");
    }

    @DisplayName("토큰에 회원 정보가 없으면 예외가 발생한다")
    @Test
    void extractMemberIdThrowsExceptionWhenSubjectIsMissing() throws Exception {
        String token = tokenWithPayload("{\"exp\":9999999999}");

        assertThatThrownBy(() -> jwtTokenService.extractMemberId("Bearer " + token))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("인증 토큰에 회원 정보가 없습니다.");
    }

    @DisplayName("토큰의 회원 정보가 UUID가 아니면 예외가 발생한다")
    @Test
    void extractMemberIdThrowsExceptionWhenSubjectIsNotUuid() throws Exception {
        String token = tokenWithPayload("{\"sub\":\"not-uuid\",\"exp\":9999999999}");

        assertThatThrownBy(() -> jwtTokenService.extractMemberId("Bearer " + token))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("인증 토큰의 회원 정보가 올바르지 않습니다.");
    }

    @DisplayName("토큰 본문을 읽을 수 없으면 예외가 발생한다")
    @Test
    void extractMemberIdThrowsExceptionWhenPayloadIsUnreadable() throws Exception {
        String token = tokenWithPayload("not-json");

        assertThatThrownBy(() -> jwtTokenService.extractMemberId("Bearer " + token))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("인증 토큰 내용을 읽을 수 없습니다.");
    }

    private String tokenWithPayload(String payloadJson) throws Exception {
        String originalToken = jwtTokenService.issueAccessToken(MEMBER_ID);
        String[] parts = originalToken.split("\\.");
        String payload = base64Url(payloadJson);
        String unsignedToken = parts[0] + "." + payload;
        java.lang.reflect.Method signMethod = JwtTokenService.class.getDeclaredMethod("sign", String.class);
        signMethod.setAccessible(true);
        return unsignedToken + "." + signMethod.invoke(jwtTokenService, unsignedToken);
    }

    private String base64Url(String value) {
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}
