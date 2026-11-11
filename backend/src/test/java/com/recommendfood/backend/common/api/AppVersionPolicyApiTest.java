package com.recommendfood.backend.common.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import com.recommendfood.backend.common.version.AppVersionPolicyController;
import com.recommendfood.backend.common.version.AppVersionWebConfig;

@WebMvcTest(controllers = AppVersionPolicyController.class, properties = {
        "app.version-policy.ios.enabled=true", "app.version-policy.ios.enforce-api-version=true",
        "app.version-policy.ios.latest-version=1.10.0", "app.version-policy.ios.minimum-supported-version=1.2.0",
        "app.version-policy.ios.store-url=https://apps.apple.com/app/id123",
        "app.version-policy.protected-paths=/api/protected/**"
})
@Import({AppVersionWebConfig.class, AppVersionPolicyApiTest.ProtectedController.class})
class AppVersionPolicyApiTest {
    @Autowired MockMvc mvc;
    @Autowired ProtectedController protectedController;

    @BeforeEach
    void resetCalls() { protectedController.calls = 0; }

    @Test
    void publicPolicyNeedsNoAuthenticationOrVersionHeadersAndIsNotCached() throws Exception {
        mvc.perform(get("/api/app/version-policy").param("platform", "ios"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.latestVersion").value("1.10.0"))
                .andExpect(jsonPath("$.minimumSupportedVersion").value("1.2.0"))
                .andExpect(jsonPath("$.storeUrl").value("https://apps.apple.com/app/id123"));
    }

    @Test
    void disabledPlatformHasNoPolicy() throws Exception {
        mvc.perform(get("/api/app/version-policy").param("platform", "android"))
                .andExpect(status().isNoContent()).andExpect(header().string("Cache-Control", "no-store"));
    }

    @Test
    void invalidPlatformIsBadRequest() throws Exception {
        mvc.perform(get("/api/app/version-policy").param("platform", "web"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fields").isArray());
    }

    @ParameterizedTest
    @ValueSource(strings = {"1.2.0", "1.2.1", "1.10.0", "2.0.0"})
    void allowsMinimumAndNewerVersions(String version) throws Exception {
        mvc.perform(post("/api/protected/write").header("X-App-Platform", "ios").header("X-App-Version", version))
                .andExpect(status().isNoContent());
        assertThat(protectedController.calls).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"1.1.99", "0.0.0", "1.2", "1.2.0+1", "unknown"})
    void rejectsOldAndMalformedVersionsBeforeSideEffects(String version) throws Exception {
        mvc.perform(post("/api/protected/write").header("X-App-Platform", "ios").header("X-App-Version", version)
                        .header("X-Request-Id", "version-test"))
                .andExpect(status().is(426))
                .andExpect(jsonPath("$.status").value(426))
                .andExpect(jsonPath("$.error").value("Upgrade Required"))
                .andExpect(jsonPath("$.message").value("앱을 최신 버전으로 업데이트해 주세요."))
                .andExpect(jsonPath("$.requestId").value("version-test"))
                .andExpect(jsonPath("$.fields").isEmpty());
        assertThat(protectedController.calls).isZero();
    }

    @Test
    void missingOrUnsupportedHeadersCannotBypassEnforcement() throws Exception {
        mvc.perform(post("/api/protected/write")).andExpect(status().is(426));
        mvc.perform(post("/api/protected/write").header("X-App-Platform", "web")).andExpect(status().is(426));
        mvc.perform(post("/api/protected/write").header("X-App-Platform", "ios")).andExpect(status().is(426));
        assertThat(protectedController.calls).isZero();
    }

    @Test
    void otherPlatformsAndUnprotectedPathsRemainAvailable() throws Exception {
        mvc.perform(post("/api/protected/write").header("X-App-Platform", "android")).andExpect(status().isNoContent());
        mvc.perform(post("/api/public/write")).andExpect(status().isNoContent());
        mvc.perform(options("/api/protected/write")).andExpect(status().isOk());
        assertThat(protectedController.calls).isEqualTo(2);
    }

    @RestController
    static class ProtectedController {
        int calls;
        @PostMapping({"/api/protected/write", "/api/public/write"})
        ResponseEntity<Void> write() { calls++; return ResponseEntity.noContent().build(); }
    }
}
