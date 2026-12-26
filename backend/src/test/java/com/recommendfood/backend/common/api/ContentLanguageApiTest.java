package com.recommendfood.backend.common.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import com.recommendfood.backend.common.localization.ContentLanguageInterceptor;
import com.recommendfood.backend.common.localization.ContentLanguageWebConfig;
import com.recommendfood.backend.common.version.AppVersionWebConfig;

@WebMvcTest(controllers = ContentLanguageApiTest.ProbeController.class, properties = {
        "app.version-policy.ios.enabled=true", "app.version-policy.ios.enforce-api-version=true",
        "app.version-policy.ios.latest-version=1.2.0", "app.version-policy.ios.minimum-supported-version=1.2.0",
        "app.version-policy.ios.store-url=https://apps.apple.com/app/id123",
        "app.version-policy.protected-paths=/api/localization-probe/write"
})
@Import({ContentLanguageWebConfig.class, AppVersionWebConfig.class, ContentLanguageApiTest.ProbeController.class})
class ContentLanguageApiTest {
    @Autowired MockMvc mvc;
    @Autowired ProbeController controller;

    @BeforeEach
    void resetCalls() {
        controller.calls = 0;
    }

    @Test
    void missingLanguagePreservesKoreanBodyAndAddsRepresentationHeaders() throws Exception {
        mvc.perform(get("/api/localization-probe"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_LANGUAGE, "ko"))
                .andExpect(header().string(HttpHeaders.VARY, "Accept-Language"))
                .andExpect(jsonPath("$.name").value("초밥"))
                .andExpect(jsonPath("$.id").value("1"))
                .andExpect(jsonPath("$.englishName").doesNotExist());
    }

    @ParameterizedTest
    @ValueSource(strings = {"ko-KR", "en-US", "ja;q=0", "ja;q=oops", "*"})
    void defaultLanguageDoesNotChangeExistingReads(String language) throws Exception {
        mvc.perform(get("/api/localization-probe").header(HttpHeaders.ACCEPT_LANGUAGE, language))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_LANGUAGE, "ko"))
                .andExpect(jsonPath("$.name").value("초밥"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"ja", "ja-JP", "en-US,ja;q=0.8,ko;q=0.5"})
    void japaneseReadReachesControllerWithNegotiatedRepresentationHeaders(String language) throws Exception {
        mvc.perform(get("/api/localization-probe").header(HttpHeaders.ACCEPT_LANGUAGE, language)
                        .header("X-Request-Id", "language-test"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_LANGUAGE, "ja"))
                .andExpect(header().string(HttpHeaders.VARY, "Accept-Language"))
                .andExpect(jsonPath("$.name").value("寿司"));
        assertThat(controller.calls).isEqualTo(1);
    }

    @Test
    void japaneseWriteStillRequiresVersionChecksBeforeSideEffects() throws Exception {
        mvc.perform(post("/api/localization-probe/write").header(HttpHeaders.ACCEPT_LANGUAGE, "ja"))
                .andExpect(status().is(426));
        assertThat(controller.calls).isZero();
        mvc.perform(post("/api/localization-probe/write"))
                .andExpect(status().is(426));
        assertThat(controller.calls).isZero();
        mvc.perform(post("/api/localization-probe/write")
                        .header(HttpHeaders.ACCEPT_LANGUAGE, "ja")
                        .header("X-App-Platform", "ios").header("X-App-Version", "1.2.0"))
                .andExpect(status().isNoContent());
        assertThat(controller.calls).isEqualTo(1);
    }

    @Test
    void optionsAndNonApiEndpointsRemainAvailable() throws Exception {
        mvc.perform(options("/api/localization-probe/write").header(HttpHeaders.ACCEPT_LANGUAGE, "ja"))
                .andExpect(status().isOk());
        mvc.perform(get("/localization-health").header(HttpHeaders.ACCEPT_LANGUAGE, "ja"))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist(HttpHeaders.CONTENT_LANGUAGE));
    }

    @Test
    void combinesRepeatedLanguageHeadersAndPreservesExistingVary() {
        var request = new MockHttpServletRequest();
        request.setMethod("GET");
        request.addHeader(HttpHeaders.ACCEPT_LANGUAGE, "ko;q=1");
        request.addHeader(HttpHeaders.ACCEPT_LANGUAGE, "ja;q=0.5");
        var response = new MockHttpServletResponse();
        response.setHeader(HttpHeaders.VARY, "Origin");
        assertThat(new ContentLanguageInterceptor().preHandle(request, response, new Object())).isTrue();
        assertThat(response.getHeaders(HttpHeaders.VARY)).containsExactly("Origin", "Accept-Language");
        assertThat(response.getHeader(HttpHeaders.CONTENT_LANGUAGE)).isEqualTo("ko");
    }

    @RestController
    static class ProbeController {
        int calls;

        @GetMapping("/api/localization-probe")
        Map<String, String> read(@org.springframework.web.bind.annotation.RequestAttribute(
                name = com.recommendfood.backend.common.localization.ContentLanguageResolver.REQUEST_ATTRIBUTE)
                com.recommendfood.common.localization.ContentLanguage language) {
            calls++;
            return Map.of("id", "1", "name", language == com.recommendfood.common.localization.ContentLanguage.JAPANESE ? "寿司" : "초밥");
        }

        @PostMapping("/api/localization-probe/write")
        ResponseEntity<Void> write() {
            calls++;
            return ResponseEntity.noContent().build();
        }

        @GetMapping("/localization-health")
        String health() {
            return "ok";
        }
    }
}
