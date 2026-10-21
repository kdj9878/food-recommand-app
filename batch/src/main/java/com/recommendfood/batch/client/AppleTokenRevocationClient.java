package com.recommendfood.batch.client;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import com.recommendfood.batch.config.AppleTokenRevocationProperties;
import com.recommendfood.common.security.AppleClientSecretGenerator;

/** Apple refresh token 철회 API 클라이언트. */
@Component
public class AppleTokenRevocationClient {
    private static final String REVOCATION_ENDPOINT = "https://appleid.apple.com/auth/revoke";

    private final AppleTokenRevocationProperties properties;
    private final AppleClientSecretGenerator clientSecretGenerator;
    private final RestClient restClient;

    /** 운영 제한 시간이 적용된 Apple 철회 클라이언트를 생성한다. */
    @Autowired
    public AppleTokenRevocationClient(
            AppleTokenRevocationProperties properties,
            AppleClientSecretGenerator clientSecretGenerator
    ) {
        this(properties, clientSecretGenerator, defaultRestClient());
    }

    AppleTokenRevocationClient(
            AppleTokenRevocationProperties properties,
            AppleClientSecretGenerator clientSecretGenerator,
            RestClient restClient
    ) {
        this.properties = properties;
        this.clientSecretGenerator = clientSecretGenerator;
        this.restClient = restClient;
    }

    /**
     * Apple refresh token을 철회한다.
     *
     * @param refreshToken 철회할 token 원문
     * @throws AppleTokenRevocationException client secret 생성, Apple API 연결 또는 응답 처리 실패
     */
    public void revoke(String refreshToken) {
        final String clientSecret;
        try {
            clientSecret = clientSecretGenerator.generate();
        } catch (IllegalStateException | IllegalArgumentException exception) {
            throw new AppleTokenRevocationException(
                    AppleTokenRevocationFailureType.CLIENT_SECRET_GENERATION,
                    "Apple client secret을 생성할 수 없습니다.",
                    exception
            );
        }

        try {
            var form = new LinkedMultiValueMap<String, String>();
            form.add("client_id", properties.clientId());
            form.add("client_secret", clientSecret);
            form.add("token", refreshToken);
            form.add("token_type_hint", "refresh_token");
            restClient.post()
                    .uri(REVOCATION_ENDPOINT)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException exception) {
            throw new AppleTokenRevocationException(
                    AppleTokenRevocationFailureType.APPLE_API_RESPONSE,
                    "Apple token 철회 API가 오류로 응답했습니다.",
                    exception
            );
        } catch (RestClientException exception) {
            throw new AppleTokenRevocationException(
                    AppleTokenRevocationFailureType.APPLE_API_CONNECTION,
                    "Apple token 철회 API에 연결할 수 없습니다.",
                    exception
            );
        }
    }

    private static RestClient defaultRestClient() {
        var requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(3));
        requestFactory.setReadTimeout(Duration.ofSeconds(5));
        return RestClient.builder().requestFactory(requestFactory).build();
    }
}
