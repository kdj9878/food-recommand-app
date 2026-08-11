package com.recommendfood.backend.member.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.recommendfood.backend.member.HistoryUsageConsentStatus;
import com.recommendfood.backend.member.internal.domain.ConsentDocument;
import com.recommendfood.backend.member.internal.domain.ConsentType;
import com.recommendfood.backend.member.internal.domain.MemberConsentDecision;
import com.recommendfood.backend.member.internal.domain.MemberProfile;
import com.recommendfood.backend.member.internal.records.HistoryUsageConsentCommand;
import com.recommendfood.backend.member.internal.repository.ConsentDocumentRepository;
import com.recommendfood.backend.member.internal.repository.MemberConsentRepository;
import com.recommendfood.backend.member.internal.repository.MemberProfileRepository;

@DataJpaTest
@Import({OptionalConsentService.class, OptionalConsentServiceTest.ClockConfig.class})
class OptionalConsentServiceTest {

    private static final Instant NOW = Instant.parse("2026-08-10T12:00:00Z");

    @Autowired
    private OptionalConsentService service;

    @Autowired
    private MemberProfileRepository memberRepository;

    @Autowired
    private ConsentDocumentRepository documentRepository;

    @Autowired
    private MemberConsentRepository consentRepository;

    @MockitoBean
    private ConsentDocumentQueryService documentQueryService;

    @MockitoBean
    private HistoryUsageConsentQueryService historyUsageQueryService;

    @MockitoBean
    private HistoryUsageConsentCommandService historyUsageCommandService;

    @DisplayName("현재 선택 문서만 결정 전 상태로 조회한다")
    @Test
    void getsOnlyCurrentOptionalDocuments() {
        MemberProfile member = memberRepository.save(member("query"));
        ConsentDocument required = documentRepository.save(document(
                ConsentType.PRIVACY_PROCESSING,
                "privacy-v1",
                true
        ));
        ConsentDocument optional = documentRepository.saveAndFlush(document(
                ConsentType.PERSONALIZED_ADS,
                "ads-v1",
                false
        ));
        given(documentQueryService.getCurrentDocuments())
                .willReturn(List.of(required, optional));

        var statuses = service.getCurrentStatuses(member.getId());

        assertThat(statuses).singleElement().satisfies(status -> {
            assertThat(status.documentId()).isEqualTo(optional.getId());
            assertThat(status.type()).isEqualTo(ConsentType.PERSONALIZED_ADS);
            assertThat(status.effectiveAt()).isEqualTo(optional.getEffectiveAt());
            assertThat(status.agreed()).isFalse();
            assertThat(status.decidedAt()).isNull();
        });
        verify(historyUsageQueryService, never()).getConsentStatus(any());
    }

    @DisplayName("이력 활용 문서는 기존 전용 동의 상태를 현재 선택 동의에 반영한다")
    @Test
    void getsHistoryUsageStatusFromDedicatedConsentModel() {
        MemberProfile member = memberRepository.save(member("history-query"));
        ConsentDocument history = documentRepository.saveAndFlush(document(
                ConsentType.HISTORY_USAGE,
                "privacy-v1",
                false
        ));
        given(documentQueryService.getCurrentDocuments()).willReturn(List.of(history));
        given(historyUsageQueryService.getConsentStatus(member.getId()))
                .willReturn(new HistoryUsageConsentStatus(
                        true,
                        "privacy-v1",
                        "privacy-v1",
                        NOW,
                        null,
                        NOW
                ));

        var statuses = service.getCurrentStatuses(member.getId());

        assertThat(statuses).singleElement().satisfies(status -> {
            assertThat(status.agreed()).isTrue();
            assertThat(status.decidedAt()).isEqualTo(NOW);
        });
    }

    @DisplayName("현재 선택 문서의 동의와 철회를 append-only 이력으로 기록한다")
    @Test
    void recordsOptionalConsentDecisions() {
        MemberProfile member = memberRepository.save(member("decision"));
        ConsentDocument optional = documentRepository.saveAndFlush(document(
                ConsentType.CRASH_DIAGNOSTICS,
                "crash-v1",
                false
        ));
        given(documentQueryService.getCurrentDocuments()).willReturn(List.of(optional));

        var agreed = service.update(member.getId(), optional.getId(), true);
        var declined = service.update(member.getId(), optional.getId(), false);

        assertThat(agreed.agreed()).isTrue();
        assertThat(declined.agreed()).isFalse();
        assertThat(declined.decidedAt()).isAfter(agreed.decidedAt());
        assertThat(consentRepository
                .findAllByMemberIdOrderByDecidedAtAscIdAsc(member.getId()))
                .extracting(consent -> consent.getDecision())
                .containsExactly(
                        MemberConsentDecision.AGREED,
                        MemberConsentDecision.DECLINED
                );
    }

    @DisplayName("현재 문서의 같은 결정을 다시 요청하면 이력을 추가하지 않는다")
    @Test
    void repeatedDecisionIsIdempotent() {
        MemberProfile member = memberRepository.save(member("idempotent"));
        ConsentDocument optional = documentRepository.saveAndFlush(document(
                ConsentType.PERSONALIZED_ADS,
                "ads-v1",
                false
        ));
        given(documentQueryService.getCurrentDocuments()).willReturn(List.of(optional));

        service.update(member.getId(), optional.getId(), true);
        service.update(member.getId(), optional.getId(), true);

        assertThat(consentRepository
                .findAllByMemberIdOrderByDecidedAtAscIdAsc(member.getId()))
                .hasSize(1);
    }

    @DisplayName("필수 문서와 현재 문서가 아닌 ID는 선택 동의로 변경할 수 없다")
    @Test
    void rejectsRequiredAndNonCurrentDocuments() {
        MemberProfile member = memberRepository.save(member("invalid"));
        ConsentDocument required = documentRepository.save(document(
                ConsentType.SERVICE_TERMS,
                "terms-v1",
                true
        ));
        ConsentDocument current = documentRepository.saveAndFlush(document(
                ConsentType.PERSONALIZED_ADS,
                "ads-v2",
                false
        ));
        given(documentQueryService.getCurrentDocuments())
                .willReturn(List.of(required, current));

        assertThatThrownBy(() -> service.update(member.getId(), required.getId(), true))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("현재 변경 가능한 개인정보 선택 동의 문서가 아닙니다.");
        assertThatThrownBy(() -> service.update(member.getId(), UUID.randomUUID(), true))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("현재 변경 가능한 개인정보 선택 동의 문서가 아닙니다.");
        assertThat(consentRepository.count()).isZero();
    }

    @DisplayName("이력 활용 선택 동의는 기존 철회 후속 처리 서비스와 동기화한다")
    @Test
    void delegatesHistoryUsageDecision() {
        MemberProfile member = memberRepository.save(member("history"));
        ConsentDocument history = documentRepository.saveAndFlush(document(
                ConsentType.HISTORY_USAGE,
                "privacy-v1",
                false
        ));
        given(documentQueryService.getCurrentDocuments()).willReturn(List.of(history));
        given(historyUsageCommandService.updateConsent(eq(member.getId()), any()))
                .willReturn(new HistoryUsageConsentStatus(
                        true,
                        "privacy-v1",
                        "privacy-v1",
                        NOW,
                        null,
                        NOW
                ));

        var status = service.update(member.getId(), history.getId(), true);

        assertThat(status.agreed()).isTrue();
        verify(historyUsageCommandService).updateConsent(
                member.getId(),
                new HistoryUsageConsentCommand(true, "privacy-v1")
        );
    }

    @DisplayName("Google 프로필 선택 동의를 철회하면 성별과 출생연도를 삭제한다")
    @Test
    void clearsGoogleProfileDataOnWithdrawal() {
        MemberProfile member = memberRepository.save(MemberProfile.create(
                "google",
                "google-profile",
                "google-profile@example.com",
                "Google Profile User",
                "회원",
                "F",
                1995
        ));
        ConsentDocument document = documentRepository.saveAndFlush(document(
                ConsentType.GOOGLE_PROFILE,
                "google-profile-v1",
                false
        ));
        given(documentQueryService.getCurrentDocuments()).willReturn(List.of(document));

        service.update(member.getId(), document.getId(), false);
        memberRepository.flush();

        MemberProfile updated = memberRepository.findById(member.getId()).orElseThrow();
        assertThat(updated.getGender()).isNull();
        assertThat(updated.getBirthYear()).isNull();
    }

    private MemberProfile member(String externalId) {
        return MemberProfile.create(
                "google",
                externalId,
                externalId + "@example.com",
                "Optional Consent User",
                "회원",
                null,
                null
        );
    }

    private ConsentDocument document(
            ConsentType type,
            String version,
            boolean required
    ) {
        return ConsentDocument.create(
                type,
                version,
                version,
                required,
                NOW.minusSeconds(60),
                "https://meochuri.xyz/privacy/" + version,
                "a".repeat(64),
                NOW.minusSeconds(120)
        );
    }

    @TestConfiguration
    static class ClockConfig {

        @Bean
        Clock clock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }
}
