package com.recommendfood.backend.member.internal.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.mock;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Set;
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
import com.recommendfood.backend.member.internal.application.RequiredConsentService;
import com.recommendfood.backend.member.internal.domain.ConsentDocument;
import com.recommendfood.backend.member.internal.domain.ConsentType;

@WebMvcTest(RequiredConsentController.class)
class RequiredConsentControllerTest {
    @MockitoBean
    private com.recommendfood.backend.member.internal.application.ConsentDocumentPresentationService presentations;

    private static final String AUTHORIZATION = "Bearer access-token";
    private static final UUID MEMBER_ID =
            UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID DOCUMENT_ID =
            UUID.fromString("22222222-2222-2222-2222-222222222222");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private JwtTokenService jwtTokenService;

    @MockitoBean
    private RequiredConsentService requiredConsentService;

    @DisplayName("JWT 회원의 중요 필수 문서 재동의 대상을 조회한다")
    @Test
    void getsPendingRequiredDocuments() throws Exception {
        given(jwtTokenService.extractMemberId(AUTHORIZATION)).willReturn(MEMBER_ID);
        ConsentDocument document = document();
        given(requiredConsentService.getPendingRequiredDocuments(MEMBER_ID))
                .willReturn(List.of(document));

        mockMvc.perform(get("/api/me/privacy/required-consents")
                        .header(HttpHeaders.AUTHORIZATION, AUTHORIZATION))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(document.getId().toString()))
                .andExpect(jsonPath("$[0].type").value("SERVICE_TERMS"))
                .andExpect(jsonPath("$[0].version").value("2026-09-01"));
    }

    @DisplayName("현재 중요 필수 문서 재동의 결정을 저장한다")
    @Test
    void recordsPendingRequiredDecisions() throws Exception {
        given(jwtTokenService.extractMemberId(AUTHORIZATION)).willReturn(MEMBER_ID);

        mockMvc.perform(put("/api/me/privacy/required-consents")
                        .header(HttpHeaders.AUTHORIZATION, AUTHORIZATION)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"documentIds":["22222222-2222-2222-2222-222222222222"]}
                                """))
                .andExpect(status().isNoContent());

        verify(requiredConsentService).recordPendingRequiredDecisions(
                MEMBER_ID,
                Set.of(DOCUMENT_ID)
        );
    }

    @DisplayName("재동의 문서 ID 목록은 비어 있을 수 없다")
    @Test
    void agreementRequiresDocumentIds() throws Exception {
        mockMvc.perform(put("/api/me/privacy/required-consents")
                        .header(HttpHeaders.AUTHORIZATION, AUTHORIZATION)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"documentIds\":[]}"))
                .andExpect(status().isBadRequest());

        verify(requiredConsentService, never())
                .recordPendingRequiredDecisions(any(), any());
    }

    private ConsentDocument document() {
        ConsentDocument document = mock(ConsentDocument.class);
        given(document.getId()).willReturn(DOCUMENT_ID);
        given(document.getType()).willReturn(ConsentType.SERVICE_TERMS);
        given(document.getVersion()).willReturn("2026-09-01");
        given(document.getTitle()).willReturn("서비스 이용약관");
        given(document.isRequired()).willReturn(true);
        given(document.getEffectiveAt()).willReturn(Instant.parse("2026-08-31T15:00:00Z"));
        given(document.getContentUrl()).willReturn("https://meochuri.xyz/legal/terms/2026-09-01");
        return document;
    }
}
