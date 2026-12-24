package com.recommendfood.backend.member.internal.api;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.recommendfood.backend.member.internal.application.ConsentDocumentQueryService;
import com.recommendfood.backend.member.internal.domain.ConsentDocument;
import com.recommendfood.backend.member.internal.domain.ConsentType;

@WebMvcTest(ConsentDocumentController.class)
class ConsentDocumentControllerTest {
    @MockitoBean
    private com.recommendfood.backend.member.internal.application.ConsentDocumentPresentationService presentations;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ConsentDocumentQueryService consentDocumentQueryService;

    @DisplayName("인증 헤더 없이 현재 개인정보 동의 문서를 조회한다")
    @Test
    void currentDocumentsCanBeReadWithoutAuthentication() throws Exception {
        ConsentDocument document = ConsentDocument.create(
                ConsentType.SERVICE_TERMS,
                "terms-v1",
                "서비스 이용약관",
                true,
                Instant.parse("2026-08-06T00:00:00Z"),
                "https://meochuri.xyz/terms/terms-v1",
                "a".repeat(64),
                Instant.parse("2026-08-05T00:00:00Z")
        );
        given(consentDocumentQueryService.getCurrentDocuments()).willReturn(List.of(document));

        mockMvc.perform(get("/api/privacy/consent-documents"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].type").value("SERVICE_TERMS"))
                .andExpect(jsonPath("$[0].version").value("terms-v1"))
                .andExpect(jsonPath("$[0].title").value("서비스 이용약관"))
                .andExpect(jsonPath("$[0].required").value(true))
                .andExpect(jsonPath("$[0].effectiveAt").value("2026-08-06T00:00:00Z"))
                .andExpect(jsonPath("$[0].contentUrl")
                        .value("https://meochuri.xyz/terms/terms-v1"))
                .andExpect(jsonPath("$[0].contentHash").doesNotExist());
    }
}
