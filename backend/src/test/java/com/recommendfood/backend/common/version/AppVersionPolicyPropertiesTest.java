package com.recommendfood.backend.common.version;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.net.URI;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

class AppVersionPolicyPropertiesTest {
    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"1", "1.0", "01.0.0", "1.0.0+1", "1.0.0-beta", "-1.0.0", "1.0.0\n", "1000000000.0.0"})
    void rejectsInvalidVersions(String version) {
        assertThatIllegalArgumentException().isThrownBy(() -> AppVersion.parse(version));
    }

    @Test
    void comparesNumericComponentsAndLimits() {
        assertThat(AppVersion.parse("1.10.0")).isGreaterThan(AppVersion.parse("1.9.9"));
        assertThat(AppVersion.parse("2.0.0")).isGreaterThan(AppVersion.parse("1.99.99"));
        assertThat(AppVersion.parse("1.0.1")).isGreaterThan(AppVersion.parse("1.0.0"));
        assertThat(AppVersion.parse("0.0.0")).isEqualByComparingTo(AppVersion.parse("0.0.0"));
        assertThat(AppVersion.parse("999999999.999999999.999999999").major()).isEqualTo(999999999);
    }

    @Test
    void defaultsAreDisabledAndPreserveExistingClients() {
        var properties = new AppVersionPolicyProperties(null, null, null);
        assertThat(properties.ios().enabled()).isFalse();
        assertThat(properties.android().enabled()).isFalse();
        assertThat(properties.enforcementEnabled()).isFalse();
        assertThat(properties.protectedPaths()).containsExactly("/api/**");
        assertThat(properties.policy("ios")).isSameAs(properties.ios());
        assertThat(properties.policy("android")).isSameAs(properties.android());
        assertThatIllegalArgumentException().isThrownBy(() -> properties.policy("web"));
    }

    @Test
    void requiresEnabledPolicyForEnforcement() {
        assertThatIllegalArgumentException().isThrownBy(() ->
                new AppVersionPolicyProperties.PlatformPolicy(false, true, null, null, null));
        assertThat(new AppVersionPolicyProperties(null, policy(true, "https://play.google.com/store/apps/details?id=test.app"), null)
                .enforcementEnabled()).isTrue();
    }

    @Test
    void rejectsReversedVersionRange() {
        assertThatIllegalArgumentException().isThrownBy(() ->
                new AppVersionPolicyProperties.PlatformPolicy(true, false, "1.0.0", "1.1.0", URI.create("https://apps.apple.com/app/id123")));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"https:/missing-host", "http://apps.apple.com/app/id123", "https://example.com/app", "https://user@apps.apple.com/app/id123"})
    void rejectsInvalidStore(String url) {
        assertThatIllegalArgumentException().isThrownBy(() -> policy(false, url));
    }

    @Test
    void rejectsStoreForWrongPlatformAndInvalidProtectedPaths() {
        assertThatIllegalArgumentException().isThrownBy(() -> new AppVersionPolicyProperties(
                policy(false, "https://play.google.com/store/apps/details?id=test.app"), null, null));
        assertThatIllegalArgumentException().isThrownBy(() -> new AppVersionPolicyProperties(
                null, policy(false, "https://apps.apple.com/app/id123"), null));
        assertThatIllegalArgumentException().isThrownBy(() -> new AppVersionPolicyProperties(null, null, List.of("/**")));
        assertThat(new AppVersionPolicyProperties(null, null, List.of()).protectedPaths()).isEmpty();
    }

    @Test
    void springBindsDefaultsAndRejectsInvalidEnabledPolicyAtStartup() {
        var runner = new ApplicationContextRunner().withUserConfiguration(Binding.class);
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(AppVersionPolicyProperties.class).ios().enabled()).isFalse();
        });
        runner.withPropertyValues("app.version-policy.ios.enabled=true").run(context -> assertThat(context).hasFailed());
        runner.withPropertyValues(
                "app.version-policy.ios.enabled=true", "app.version-policy.ios.latest-version=1.10.0",
                "app.version-policy.ios.minimum-supported-version=1.2.0",
                "app.version-policy.ios.store-url=https://apps.apple.com/app/id123",
                "app.version-policy.protected-paths=/api/foods/**,/api/me/**"
        ).run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(AppVersionPolicyProperties.class).protectedPaths()).hasSize(2);
        });
    }

    private AppVersionPolicyProperties.PlatformPolicy policy(boolean enforce, String url) {
        return new AppVersionPolicyProperties.PlatformPolicy(true, enforce, "1.10.0", "1.2.0", url == null ? null : URI.create(url));
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(AppVersionPolicyProperties.class)
    static class Binding { }
}
