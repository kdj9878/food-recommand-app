package com.recommendfood.backend.member.internal.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.recommendfood.backend.common.JwtTokenService;
import com.recommendfood.backend.member.internal.application.OptionalConsentService;
import com.recommendfood.backend.member.internal.domain.ConsentType;
import com.recommendfood.backend.member.internal.records.OptionalConsentStatus;

@WebMvcTest(OptionalConsentController.class)
class OptionalConsentControllerTest {
    @MockitoBean
    private com.recommendfood.backend.member.internal.application.ConsentDocumentPresentationService presentations;

    private static final String AUTHORIZATION = "Bearer access-token";
    private static final UUID MEMBER_ID =
            UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID DOCUMENT_ID =
            UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final Instant DECIDED_AT =
            Instant.parse("2026-08-10T12:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private JwtTokenService jwtTokenService;

    @MockitoBean
    private OptionalConsentService optionalConsentService;

    @DisplayName("JWT 회원의 현재 개인정보 선택 동의를 조회한다")
    @Test
    void getsCurrentOptionalConsents() throws Exception {
        given(jwtTokenService.extractMemberId(AUTHORIZATION)).willReturn(MEMBER_ID);
        given(optionalConsentService.getCurrentStatuses(MEMBER_ID))
                .willReturn(List.of(consentStatus(false)));

        mockMvc.perform(get("/api/me/privacy/optional-consents")
                        .header(HttpHeaders.AUTHORIZATION, AUTHORIZATION))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].documentId").value(DOCUMENT_ID.toString()))
                .andExpect(jsonPath("$[0].type").value("PERSONALIZED_ADS"))
                .andExpect(jsonPath("$[0].effectiveAt").value("2026-08-01T00:00:00Z"))
                .andExpect(jsonPath("$[0].agreed").value(false));
    }

    @DisplayName("현재 선택 문서에 대한 동의 결정을 변경한다")
    @Test
    void updatesOptionalConsent() throws Exception {
        given(jwtTokenService.extractMemberId(AUTHORIZATION)).willReturn(MEMBER_ID);
        given(optionalConsentService.update(MEMBER_ID, DOCUMENT_ID, true))
                .willReturn(consentStatus(true));

        mockMvc.perform(put("/api/me/privacy/optional-consents/{documentId}", DOCUMENT_ID)
                        .header(HttpHeaders.AUTHORIZATION, AUTHORIZATION)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"agreed\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.agreed").value(true))
                .andExpect(jsonPath("$.effectiveAt").value("2026-08-01T00:00:00Z"))
                .andExpect(jsonPath("$.decidedAt").value("2026-08-10T12:00:00Z"));

        verify(optionalConsentService).update(MEMBER_ID, DOCUMENT_ID, true);
    }

    @DisplayName("선택 동의 변경 여부는 필수다")
    @Test
    void updateRequiresAgreedFlag() throws Exception {
        mockMvc.perform(put("/api/me/privacy/optional-consents/{documentId}", DOCUMENT_ID)
                        .header(HttpHeaders.AUTHORIZATION, AUTHORIZATION)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());

        verify(optionalConsentService, never()).update(any(), any(), anyBoolean());
    }

    private OptionalConsentStatus consentStatus(boolean agreed) {
        return new OptionalConsentStatus(
                DOCUMENT_ID,
                ConsentType.PERSONALIZED_ADS,
                "ads-v1",
                "맞춤형 광고 활용 동의",
                "https://meochuri.xyz/privacy/ads-v1",
                Instant.parse("2026-08-01T00:00:00Z"),
                agreed,
                DECIDED_AT
        );
    }
}
