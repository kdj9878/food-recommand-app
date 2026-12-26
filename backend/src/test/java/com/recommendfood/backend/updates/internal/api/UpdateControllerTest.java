package com.recommendfood.backend.updates.internal.api;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.recommendfood.backend.updates.internal.application.UpdateService;

@WebMvcTest(controllers = UpdateController.class, properties = {
        "app.version-policy.ios.enabled=true", "app.version-policy.ios.enforce-api-version=true",
        "app.version-policy.ios.latest-version=1.0.3", "app.version-policy.ios.minimum-supported-version=1.0.2",
        "app.version-policy.ios.store-url=https://apps.apple.com/app/id123",
        "app.version-policy.protected-paths=/api/**"
})
class UpdateControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean UpdateService service;

    @Test
    void publicEndpointIncludesDetailsAndNullableVersionWithoutAuthentication() throws Exception {
        when(service.list(null, 20, com.recommendfood.common.localization.ContentLanguage.KOREAN)).thenReturn(new UpdateService.UpdatePage(List.of(
                new UpdateService.UpdateItem(1, "음식 추가", null, Instant.parse("2026-11-12T00:00:00Z"),
                        List.of(new UpdateService.ChangeItem("FOOD", "새로운 음식 추가")))), "next"));
        mvc.perform(get("/api/updates"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.items[0].id").value(1))
                .andExpect(jsonPath("$.items[0].appVersion").isEmpty())
                .andExpect(jsonPath("$.items[0].publishedAt").value("2026-11-12T00:00:00Z"))
                .andExpect(jsonPath("$.items[0].changes[0].category").value("FOOD"))
                .andExpect(jsonPath("$.nextCursor").value("next"));
    }

    @Test
    void cursorAndSizeAreForwardedAndBadCursorUsesStandardError() throws Exception {
        when(service.list("bad", 5, com.recommendfood.common.localization.ContentLanguage.KOREAN)).thenThrow(new IllegalArgumentException("Invalid update cursor."));
        mvc.perform(get("/api/updates").param("cursor", "bad").param("size", "5"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fields").isArray());
    }

    @Test
    void nonNumericSizeUsesStandardError() throws Exception {
        mvc.perform(get("/api/updates").param("size", "invalid"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400));
        verifyNoInteractions(service);
    }

    @Test
    void japaneseRequestReachesLocalizedServiceWithoutGlobal503() throws Exception {
        var language = com.recommendfood.common.localization.ContentLanguage.JAPANESE;
        when(service.list(null, 20, language)).thenReturn(new UpdateService.UpdatePage(List.of(), null));
        mvc.perform(get("/api/updates").header("Accept-Language", "ja-JP"))
                .andExpect(status().isOk()).andExpect(header().string("Content-Language", "ja"))
                .andExpect(jsonPath("$.items").isEmpty()).andExpect(jsonPath("$.nextCursor").isEmpty());
        verify(service).list(null, 20, language);
    }
}
