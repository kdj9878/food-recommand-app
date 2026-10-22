package com.recommendfood.backend.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;

class SsoPropertiesTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(TestConfiguration.class)
            .withPropertyValues(
                    "app.sso.google-client-id=google-client-id",
                    "app.sso.apple-team-id=TEAM123456",
                    "app.sso.apple-key-id=KEY1234567",
                    "app.sso.apple-private-key=private-key"
            );

    @DisplayName("Apple 로그인 서버 설정이 모두 있으면 검증을 통과한다")
    @Test
    void acceptsCompleteAppleConfiguration() {
        SsoProperties properties = new SsoProperties(
                "google-client-id",
                "xyz.meochuri.app.dev",
                "TEAM123456",
                "KEY1234567",
                "private-key"
        );

        assertThat(validator.validate(properties)).isEmpty();
    }

    @DisplayName("Apple client ID가 비어 있으면 설정 이름을 포함해 기동 검증에 실패한다")
    @Test
    void rejectsMissingAppleClientId() {
        SsoProperties properties = new SsoProperties(
                "google-client-id",
                " ",
                "TEAM123456",
                "KEY1234567",
                "private-key"
        );

        Set<ConstraintViolation<SsoProperties>> violations = validator.validate(properties);

        assertThat(violations)
                .extracting(ConstraintViolation::getMessage)
                .containsExactly("APPLE_CLIENT_ID must be configured");
    }

    @DisplayName("Spring 설정 바인딩은 Apple client ID 누락 시 애플리케이션 컨텍스트를 시작하지 않는다")
    @Test
    void preventsStartupWhenAppleClientIdIsMissing() {
        contextRunner.run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure())
                    .hasMessageContaining("app.sso")
                    .rootCause()
                    .hasMessageContaining("APPLE_CLIENT_ID must be configured");
        });
    }

    @DisplayName("Apple client secret 필수 설정이 비어 있으면 각 환경변수 이름을 안내한다")
    @Test
    void rejectsMissingAppleClientSecretConfiguration() {
        SsoProperties properties = new SsoProperties(
                "google-client-id",
                "xyz.meochuri.app.dev",
                "",
                "",
                ""
        );

        Set<ConstraintViolation<SsoProperties>> violations = validator.validate(properties);

        assertThat(violations)
                .extracting(ConstraintViolation::getMessage)
                .containsExactlyInAnyOrder(
                        "APPLE_TEAM_ID must be configured",
                        "APPLE_KEY_ID must be configured",
                        "APPLE_PRIVATE_KEY must be configured"
                );
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(SsoProperties.class)
    static class TestConfiguration {
    }
}
