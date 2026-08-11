package com.recommendfood.backend.member.internal.api;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.mockito.ArgumentMatchers.any;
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
import org.springframework.test.util.ReflectionTestUtils;

import com.recommendfood.backend.common.JwtTokenService;
import com.recommendfood.backend.member.internal.application.RequiredConsentService;
import com.recommendfood.backend.member.internal.domain.ConsentDocument;
import com.recommendfood.backend.member.internal.domain.ConsentType;

@WebMvcTest(RequiredConsentController.class)
class RequiredConsentControllerTest {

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

    @DisplayName("JWT 회원에게 동의가 필요한 현재 필수 문서를 조회한다")
    @Test
    void getsPendingRequiredDocuments() throws Exception {
        given(jwtTokenService.extractMemberId(AUTHORIZATION)).willReturn(MEMBER_ID);
        given(requiredConsentService.getPendingRequiredDocuments(MEMBER_ID))
                .willReturn(List.of(document()));

        mockMvc.perform(get("/api/me/privacy/required-consents")
                        .header(HttpHeaders.AUTHORIZATION, AUTHORIZATION))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(DOCUMENT_ID.toString()))
                .andExpect(jsonPath("$[0].version").value("terms-v2"))
                .andExpect(jsonPath("$[0].required").value(true));
    }

    @DisplayName("JWT 회원의 현재 필수 문서 동의를 저장한다")
    @Test
    void agreesToPendingRequiredDocuments() throws Exception {
        given(jwtTokenService.extractMemberId(AUTHORIZATION)).willReturn(MEMBER_ID);

        mockMvc.perform(put("/api/me/privacy/required-consents")
                        .header(HttpHeaders.AUTHORIZATION, AUTHORIZATION)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"documentIds\":[\"" + DOCUMENT_ID + "\"]}"))
                .andExpect(status().isNoContent());

        verify(requiredConsentService).recordPendingRequiredAgreements(
                MEMBER_ID,
                Set.of(DOCUMENT_ID)
        );
    }

    @DisplayName("필수 동의 문서 ID 목록은 비어 있을 수 없다")
    @Test
    void agreementRequiresDocumentIds() throws Exception {
        mockMvc.perform(put("/api/me/privacy/required-consents")
                        .header(HttpHeaders.AUTHORIZATION, AUTHORIZATION)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"documentIds\":[]}"))
                .andExpect(status().isBadRequest());

        verify(requiredConsentService, never())
                .recordPendingRequiredAgreements(any(), any());
    }

    private ConsentDocument document() {
        ConsentDocument document = ConsentDocument.create(
                ConsentType.SERVICE_TERMS,
                "terms-v2",
                "서비스 이용약관",
                true,
                Instant.parse("2026-08-10T00:00:00Z"),
                "https://meochuri.xyz/terms/terms-v2",
                "a".repeat(64),
                Instant.parse("2026-08-09T00:00:00Z")
        );
        ReflectionTestUtils.setField(document, "id", DOCUMENT_ID);
        return document;
    }
}
