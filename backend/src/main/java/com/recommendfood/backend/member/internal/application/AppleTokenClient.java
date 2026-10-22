package com.recommendfood.backend.member.internal.application;

import static com.recommendfood.common.utils.TextUtils.isBlank;

import java.time.Duration;
import java.util.Set;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import lombok.extern.slf4j.Slf4j;
import com.fasterxml.jackson.databind.ObjectMapper;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.recommendfood.backend.common.ApiAuthenticationException;
import com.recommendfood.backend.common.ExternalServiceUnavailableException;
import com.recommendfood.backend.common.SsoProperties;
import com.recommendfood.common.security.AppleClientSecretGenerator;

/** Apple authorization code를 token API에서 검증하고 사용자 token으로 교환하는 클라이언트. */
@Component
@Slf4j
class AppleTokenClient {
    private static final String TOKEN_ENDPOINT = "https://appleid.apple.com/auth/token";
    private static final Set<String> SAFE_ERROR_CODES = Set.of(
            "invalid_request", "invalid_client", "invalid_grant", "unauthorized_client",
            "unsupported_grant_type", "invalid_scope", "server_error", "temporarily_unavailable"
    );
    private static final ObjectMapper ERROR_MAPPER = new ObjectMapper();

    private final String clientId;
    private final AppleClientSecretGenerator clientSecretGenerator;
    private final RestClient restClient;

    @Autowired
    AppleTokenClient(SsoProperties properties, AppleClientSecretGenerator clientSecretGenerator) {
        this(properties.appleClientId(), clientSecretGenerator, defaultRestClient());
    }

    AppleTokenClient(
            String clientId,
            AppleClientSecretGenerator clientSecretGenerator,
            RestClient restClient
    ) {
        this.clientId = clientId;
        this.clientSecretGenerator = clientSecretGenerator;
        this.restClient = restClient;
    }

    /**
     * 일회용 authorization code를 Apple token으로 교환한다.
     *
     * @param authorizationCode Apple 인증 응답의 1회용 code
     * @return 검증에 사용할 ID Token과 향후 철회에 사용할 refresh token
     * @throws ApiAuthenticationException code가 만료·재사용되었거나 Apple이 요청을 거부한 경우
     * @throws ExternalServiceUnavailableException Apple API 연결 또는 응답 처리에 실패한 경우
     */
    AppleTokenResponse exchange(String authorizationCode) {
        var form = new LinkedMultiValueMap<String, String>();
        form.add("client_id", clientId);
        form.add("client_secret", clientSecretGenerator.generate());
        form.add("code", authorizationCode);
        form.add("grant_type", "authorization_code");

        try {
            AppleTokenResponse response = restClient.post()
                    .uri(TOKEN_ENDPOINT)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(AppleTokenResponse.class);
            if (response == null || isBlank(response.idToken()) || isBlank(response.refreshToken())) {
                log.warn("Apple authentication failed. stage=code_exchange, reason=incomplete_token_response");
                throw unavailable();
            }
            return response;
        } catch (RestClientResponseException exception) {
            log.warn("Apple authentication failed. stage=code_exchange, status={}, appleError={}",
                    exception.getStatusCode().value(), safeErrorCode(exception));
            if (exception.getStatusCode().is4xxClientError()) {
                throw expiredAuthorization();
            }
            throw unavailable();
        } catch (RestClientException exception) {
            log.warn("Apple authentication failed. stage=code_exchange, reason=connection_or_response_failure");
            throw unavailable();
        }
    }

    private String safeErrorCode(RestClientResponseException exception) {
        try {
            String code = ERROR_MAPPER.readTree(exception.getResponseBodyAsString())
                    .path("error").asText();
            return SAFE_ERROR_CODES.contains(code) ? code : "unknown";
        } catch (java.io.IOException | RuntimeException ignored) {
            // 외부 응답 본문과 오류 설명 대신 허용된 코드만 기록
            return "unknown";
        }
    }

    private ApiAuthenticationException expiredAuthorization() {
        return new ApiAuthenticationException("Apple 인증 정보가 만료되었습니다. 다시 로그인해 주세요.");
    }

    private ExternalServiceUnavailableException unavailable() {
        return new ExternalServiceUnavailableException("Apple 로그인 서비스에 연결할 수 없습니다.");
    }

    private static RestClient defaultRestClient() {
        var requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(3));
        requestFactory.setReadTimeout(Duration.ofSeconds(5));
        return RestClient.builder().requestFactory(requestFactory).build();
    }

    record AppleTokenResponse(
            @JsonProperty("id_token") String idToken,
            @JsonProperty("refresh_token") String refreshToken
    ) {}
}
