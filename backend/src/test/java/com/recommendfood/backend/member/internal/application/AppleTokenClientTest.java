package com.recommendfood.backend.member.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withBadRequest;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.io.IOException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.ValueSource;

import com.recommendfood.backend.common.ApiAuthenticationException;
import com.recommendfood.backend.common.ExternalServiceUnavailableException;
import com.recommendfood.common.security.AppleClientSecretGenerator;

@ExtendWith(MockitoExtension.class)
@ExtendWith(OutputCaptureExtension.class)
class AppleTokenClientTest {
    @Mock AppleClientSecretGenerator clientSecretGenerator;

    private MockRestServiceServer server;
    private AppleTokenClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = new AppleTokenClient("xyz.meochuri.app", clientSecretGenerator, builder.build());
        org.mockito.Mockito.lenient()
                .when(clientSecretGenerator.generate())
                .thenReturn("client-secret");
    }

    @DisplayName("authorization code를 form 요청으로 전송하고 ID Token과 refresh token을 반환한다")
    @Test
    void exchangesAuthorizationCode() {
        server.expect(requestTo("https://appleid.apple.com/auth/token"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_FORM_URLENCODED))
                .andExpect(content().formData(
                        org.springframework.util.CollectionUtils.toMultiValueMap(java.util.Map.of(
                                "client_id", java.util.List.of("xyz.meochuri.app"),
                                "client_secret", java.util.List.of("client-secret"),
                                "code", java.util.List.of("authorization-code"),
                                "grant_type", java.util.List.of("authorization_code")
                        ))
                ))
                .andRespond(withSuccess("""
                        {
                          "access_token": "access",
                          "token_type": "Bearer",
                          "expires_in": 3600,
                          "refresh_token": "apple-refresh-token",
                          "id_token": "exchanged-id-token"
                        }
                        """, MediaType.APPLICATION_JSON));

        AppleTokenClient.AppleTokenResponse response = client.exchange("authorization-code");

        assertThat(response.idToken()).isEqualTo("exchanged-id-token");
        assertThat(response.refreshToken()).isEqualTo("apple-refresh-token");
        server.verify();
    }

    @DisplayName("운영 생성자는 SSO 설정과 기본 HTTP 제한 시간으로 클라이언트를 구성한다")
    @Test
    void createsClientFromProperties() {
        var properties = new com.recommendfood.backend.common.SsoProperties(
                "google-client", "xyz.meochuri.app", "team", "key", "private-key"
        );

        AppleTokenClient productionClient = new AppleTokenClient(properties, clientSecretGenerator);

        assertThat(productionClient).isNotNull();
    }

    @DisplayName("Apple이 authorization code를 거부하면 재인증이 필요한 401 예외로 변환한다")
    @Test
    void mapsRejectedCodeToAuthenticationError() {
        server.expect(requestTo("https://appleid.apple.com/auth/token"))
                .andRespond(withBadRequest().body("{\"error\":\"invalid_grant\"}"));

        assertThatThrownBy(() -> client.exchange("expired-code"))
                .isInstanceOf(ApiAuthenticationException.class)
                .hasMessage("Apple 인증 정보가 만료되었습니다. 다시 로그인해 주세요.");
    }

    @ParameterizedTest
    @MethodSource("appleErrorResponses")
    void logsOnlyAllowedAppleErrorCodes(String body, String expectedCode, CapturedOutput output) {
        server.expect(requestTo("https://appleid.apple.com/auth/token"))
                .andRespond(withBadRequest().body(body));

        assertThatThrownBy(() -> client.exchange("secret-authorization-code"))
                .isInstanceOf(ApiAuthenticationException.class);

        assertThat(output.getOut()).contains("stage=code_exchange, status=400, appleError=" + expectedCode)
                .doesNotContain("secret-authorization-code", "private-diagnostic", "client-secret");
        server.verify();
    }

    private static java.util.stream.Stream<Arguments> appleErrorResponses() {
        return java.util.stream.Stream.of(
                Arguments.of("{\"error\":\"invalid_client\",\"error_description\":\"private-diagnostic\"}", "invalid_client"),
                Arguments.of("{\"error\":\"invalid_grant\"}", "invalid_grant"),
                Arguments.of("{\"error\":\"private-diagnostic\"}", "unknown"),
                Arguments.of("{\"error_description\":\"private-diagnostic\"}", "unknown"),
                Arguments.of("private-diagnostic", "unknown"),
                Arguments.of("null", "unknown"),
                Arguments.of("", "unknown")
        );
    }

    @DisplayName("Apple token API 서버 오류는 일시 장애로 변환한다")
    @Test
    void mapsServerErrorToUnavailable() {
        server.expect(requestTo("https://appleid.apple.com/auth/token"))
                .andRespond(withServerError());

        assertThatThrownBy(() -> client.exchange("authorization-code"))
                .isInstanceOf(ExternalServiceUnavailableException.class)
                .hasMessage("Apple 로그인 서비스에 연결할 수 없습니다.");
    }

    @DisplayName("Apple token API 연결 실패는 일시 장애로 변환한다")
    @Test
    void mapsConnectionFailureToUnavailable() {
        server.expect(requestTo("https://appleid.apple.com/auth/token"))
                .andRespond(withException(new IOException("connection failed")));

        assertThatThrownBy(() -> client.exchange("authorization-code"))
                .isInstanceOf(ExternalServiceUnavailableException.class)
                .hasMessage("Apple 로그인 서비스에 연결할 수 없습니다.");
    }

    @DisplayName("Apple token API의 해석할 수 없는 응답은 일시 장애로 변환한다")
    @Test
    void mapsMalformedResponseToUnavailable() {
        server.expect(requestTo("https://appleid.apple.com/auth/token"))
                .andRespond(withSuccess("not-json", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.exchange("authorization-code"))
                .isInstanceOf(ExternalServiceUnavailableException.class)
                .hasMessage("Apple 로그인 서비스에 연결할 수 없습니다.");
    }

    @DisplayName("필수 token이 없는 성공 응답은 일시 장애로 처리한다")
    @Test
    void rejectsIncompleteSuccessResponse() {
        server.expect(requestTo("https://appleid.apple.com/auth/token"))
                .andRespond(withSuccess("{\"id_token\":\"id-token\"}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.exchange("authorization-code"))
                .isInstanceOf(ExternalServiceUnavailableException.class)
                .hasMessage("Apple 로그인 서비스에 연결할 수 없습니다.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "{}", "{\"id_token\":\"\",\"refresh_token\":\"refresh\"}"})
    void rejectsEmptyOrMissingIdToken(String body, CapturedOutput output) {
        server.expect(requestTo("https://appleid.apple.com/auth/token"))
                .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.exchange("authorization-code"))
                .isInstanceOf(ExternalServiceUnavailableException.class);
        assertThat(output.getOut()).contains("reason=incomplete_token_response");
    }
}
