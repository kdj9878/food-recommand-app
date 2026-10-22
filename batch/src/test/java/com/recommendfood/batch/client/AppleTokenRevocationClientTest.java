package com.recommendfood.batch.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.util.CollectionUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.ResourceAccessException;

import com.recommendfood.batch.config.AppleTokenRevocationProperties;
import com.recommendfood.common.security.AppleClientSecretGenerator;

class AppleTokenRevocationClientTest {
    private MockRestServiceServer server;
    private AppleTokenRevocationClient client;
    private AppleClientSecretGenerator generator;

    @BeforeEach
    void setUp() {
        AppleTokenRevocationProperties properties = new AppleTokenRevocationProperties(
                true, "0 * * * * *", 20, 10,
                Duration.ofMinutes(1), Duration.ofHours(6),
                "xyz.meochuri.app", "team", "key", "private",
                "v1=" + Base64.getEncoder().encodeToString(new byte[32])
        );
        generator = mock(AppleClientSecretGenerator.class);
        when(generator.generate()).thenReturn("client-secret");
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = new AppleTokenRevocationClient(properties, generator, builder.build());
    }

    @DisplayName("refresh token을 token type hint와 함께 Apple 철회 API로 전송한다")
    @Test
    void revokesRefreshToken() {
        server.expect(once(), requestTo("https://appleid.apple.com/auth/revoke"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_FORM_URLENCODED))
                .andExpect(content().formData(CollectionUtils.toMultiValueMap(Map.of(
                        "client_id", List.of("xyz.meochuri.app"),
                        "client_secret", List.of("client-secret"),
                        "token", List.of("apple-refresh-token"),
                        "token_type_hint", List.of("refresh_token")
                ))))
                .andRespond(withSuccess());

        client.revoke("apple-refresh-token");

        server.verify();
    }

    @DisplayName("Apple 철회 API 장애는 재시도 가능한 예외로 변환한다")
    @Test
    void mapsFailureToRetryableException() {
        server.expect(requestTo("https://appleid.apple.com/auth/revoke"))
                .andRespond(withServerError());

        assertThatThrownBy(() -> client.revoke("apple-refresh-token"))
                .isInstanceOfSatisfying(
                        AppleTokenRevocationException.class,
                        exception -> assertThat(exception.failureType())
                                .isEqualTo(AppleTokenRevocationFailureType.APPLE_API_RESPONSE)
                )
                .hasMessage("Apple token 철회 API가 오류로 응답했습니다.");
    }

    @DisplayName("Apple API 연결 장애를 응답 오류와 구분한다")
    @Test
    void classifiesConnectionFailure() {
        server.expect(requestTo("https://appleid.apple.com/auth/revoke"))
                .andRespond(request -> {
                    throw new ResourceAccessException("connection failed");
                });

        assertThatThrownBy(() -> client.revoke("apple-refresh-token"))
                .isInstanceOfSatisfying(
                        AppleTokenRevocationException.class,
                        exception -> assertThat(exception.failureType())
                                .isEqualTo(AppleTokenRevocationFailureType.APPLE_API_CONNECTION)
                );
    }

    @DisplayName("client secret 생성 실패를 Apple API 장애와 구분한다")
    @Test
    void classifiesClientSecretFailure() {
        when(generator.generate()).thenThrow(new IllegalStateException("invalid private key"));

        assertThatThrownBy(() -> client.revoke("apple-refresh-token"))
                .isInstanceOfSatisfying(
                        AppleTokenRevocationException.class,
                        exception -> assertThat(exception.failureType())
                                .isEqualTo(
                                        AppleTokenRevocationFailureType.CLIENT_SECRET_GENERATION
                                )
                )
                .hasMessage("Apple client secret을 생성할 수 없습니다.");
    }
}
