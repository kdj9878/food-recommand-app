package com.recommendfood.backend.member.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.recommendfood.backend.member.internal.domain.ConsentDocument;
import com.recommendfood.backend.member.internal.domain.ConsentType;
import com.recommendfood.backend.member.internal.domain.MemberConsent;
import com.recommendfood.backend.member.internal.domain.MemberConsentDecision;
import com.recommendfood.backend.member.internal.domain.MemberProfile;
import com.recommendfood.backend.member.internal.repository.ConsentDocumentRepository;
import com.recommendfood.backend.member.internal.repository.MemberConsentRepository;
import com.recommendfood.backend.member.internal.repository.MemberProfileRepository;

@DataJpaTest
@Import({RequiredConsentService.class, RequiredConsentServiceTest.ClockConfig.class})
class RequiredConsentServiceTest {

    private static final Instant NOW = Instant.parse("2026-08-06T12:00:00Z");

    @Autowired
    private RequiredConsentService requiredConsentService;

    @Autowired
    private ConsentDocumentRepository consentDocumentRepository;

    @Autowired
    private MemberConsentRepository memberConsentRepository;

    @Autowired
    private MemberProfileRepository memberProfileRepository;

    @MockitoBean
    private ConsentDocumentQueryService consentDocumentQueryService;

    @DisplayName("현재 필수 문서 ID가 모두 제출되면 동의 이력을 저장한다")
    @Test
    void recordRequiredAgreementsSavesEveryCurrentRequiredDocument() {
        MemberProfile member = memberProfileRepository.save(member("success"));
        ConsentDocument terms = consentDocumentRepository.saveAndFlush(document(
                ConsentType.SERVICE_TERMS,
                "terms-v1",
                true
        ));
        ConsentDocument privacy = consentDocumentRepository.saveAndFlush(document(
                ConsentType.PRIVACY_PROCESSING,
                "privacy-v1",
                true
        ));
        ConsentDocument optional = consentDocumentRepository.saveAndFlush(document(
                ConsentType.HISTORY_USAGE,
                "history-v1",
                false
        ));
        given(consentDocumentQueryService.getCurrentDocuments())
                .willReturn(List.of(terms, privacy, optional));

        requiredConsentService.recordRequiredAgreements(
                member,
                Set.of(terms.getId(), privacy.getId())
        );
        memberConsentRepository.flush();

        assertThat(memberConsentRepository
                .findAllByMemberIdOrderByDecidedAtAscIdAsc(member.getId()))
                .hasSize(2)
                .allSatisfy(consent -> {
                    assertThat(consent.getDecision()).isEqualTo(MemberConsentDecision.AGREED);
                    assertThat(consent.getDecidedAt()).isEqualTo(NOW);
                })
                .extracting(MemberConsent::getDocument)
                .containsExactlyInAnyOrder(terms, privacy);
    }

    @DisplayName("현재 필수 문서가 하나라도 누락되면 동의 이력을 저장하지 않는다")
    @Test
    void recordRequiredAgreementsRejectsMissingRequiredDocument() {
        MemberProfile member = memberProfileRepository.save(member("missing"));
        ConsentDocument terms = consentDocumentRepository.saveAndFlush(document(
                ConsentType.SERVICE_TERMS,
                "terms-v1",
                true
        ));
        ConsentDocument privacy = consentDocumentRepository.saveAndFlush(document(
                ConsentType.PRIVACY_PROCESSING,
                "privacy-v1",
                true
        ));
        given(consentDocumentQueryService.getCurrentDocuments())
                .willReturn(List.of(terms, privacy));

        assertThatThrownBy(() -> requiredConsentService.recordRequiredAgreements(
                member,
                Set.of(terms.getId())
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("현재 필수 개인정보 동의 문서가 누락되었거나 유효하지 않습니다.");

        assertThat(memberConsentRepository.count()).isZero();
    }

    @DisplayName("구버전 또는 알 수 없는 문서 ID가 포함되면 요청을 거부한다")
    @Test
    void recordRequiredAgreementsRejectsNonCurrentDocumentId() {
        MemberProfile member = memberProfileRepository.save(member("stale"));
        ConsentDocument current = consentDocumentRepository.saveAndFlush(document(
                ConsentType.SERVICE_TERMS,
                "terms-v2",
                true
        ));
        ConsentDocument old = consentDocumentRepository.saveAndFlush(document(
                ConsentType.SERVICE_TERMS,
                "terms-v1",
                true
        ));
        given(consentDocumentQueryService.getCurrentDocuments()).willReturn(List.of(current));

        assertThatThrownBy(() -> requiredConsentService.recordRequiredAgreements(
                member,
                Set.of(old.getId())
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("현재 필수 개인정보 동의 문서가 누락되었거나 유효하지 않습니다.");

        assertThat(memberConsentRepository.count()).isZero();
    }

    @DisplayName("현재 시행 중인 필수 문서가 없으면 회원가입을 닫힌 상태로 실패시킨다")
    @Test
    void recordRequiredAgreementsFailsClosedWhenRequiredDocumentsAreNotConfigured() {
        MemberProfile member = memberProfileRepository.save(member("no-required-document"));
        given(consentDocumentQueryService.getCurrentDocuments()).willReturn(List.of());

        assertThatThrownBy(() -> requiredConsentService.recordRequiredAgreements(
                member,
                Set.of()
        ))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("현재 시행 중인 필수 개인정보 동의 문서가 없습니다.");

        assertThat(memberConsentRepository.count()).isZero();
    }

    @DisplayName("구버전 동의가 있으면 현재 필수 문서를 동의 대상으로 반환한다")
    @Test
    void getsPendingCurrentRequiredDocuments() {
        MemberProfile member = memberProfileRepository.save(member("pending-query"));
        ConsentDocument old = consentDocumentRepository.saveAndFlush(document(
                ConsentType.SERVICE_TERMS,
                "terms-v1",
                true
        ));
        ConsentDocument current = consentDocumentRepository.saveAndFlush(document(
                ConsentType.SERVICE_TERMS,
                "terms-v2",
                true
        ));
        memberConsentRepository.saveAndFlush(MemberConsent.record(
                member,
                old,
                MemberConsentDecision.AGREED,
                NOW
        ));
        given(consentDocumentQueryService.getCurrentDocuments()).willReturn(List.of(current));

        assertThat(requiredConsentService.getPendingRequiredDocuments(member.getId()))
                .containsExactly(current);
    }

    @DisplayName("중요하지 않은 필수 문서 개정은 기존 회원 확인 대상에서 제외한다")
    @Test
    void excludesNoticeOnlyRequiredDocumentForExistingMember() {
        MemberProfile member = memberProfileRepository.save(member("notice-only"));
        ConsentDocument previous = consentDocumentRepository.saveAndFlush(document(
                ConsentType.SERVICE_TERMS,
                "terms-v1",
                true
        ));
        memberConsentRepository.saveAndFlush(MemberConsent.record(
                member,
                previous,
                MemberConsentDecision.AGREED,
                NOW
        ));
        ConsentDocument current = consentDocumentRepository.saveAndFlush(document(
                ConsentType.SERVICE_TERMS,
                "terms-v2",
                true,
                "terms-v1"
        ));
        given(consentDocumentQueryService.getCurrentDocuments()).willReturn(List.of(current));

        assertThat(requiredConsentService.getPendingRequiredDocuments(member.getId()))
                .isEmpty();
    }

    @DisplayName("안내용 개정 전에 중요한 변경을 확인하지 않은 회원은 현재 문서를 확인한다")
    @Test
    void keepsMaterialConfirmationPendingAfterNoticeOnlyRevision() {
        MemberProfile member = memberProfileRepository.save(member("missed-material"));
        ConsentDocument initial = consentDocumentRepository.saveAndFlush(document(
                ConsentType.SERVICE_TERMS,
                "terms-v1",
                true
        ));
        memberConsentRepository.saveAndFlush(MemberConsent.record(
                member,
                initial,
                MemberConsentDecision.AGREED,
                NOW
        ));
        ConsentDocument current = consentDocumentRepository.saveAndFlush(document(
                ConsentType.SERVICE_TERMS,
                "terms-v3",
                true,
                "terms-v2"
        ));
        given(consentDocumentQueryService.getCurrentDocuments()).willReturn(List.of(current));

        assertThat(requiredConsentService.getPendingRequiredDocuments(member.getId()))
                .containsExactly(current);
    }

    @DisplayName("신규 회원은 중요하지 않은 개정본도 현재 필수 문서로 확인한다")
    @Test
    void requiresNoticeOnlyDocumentForNewMember() {
        MemberProfile member = memberProfileRepository.save(member("new-notice-only"));
        ConsentDocument current = consentDocumentRepository.saveAndFlush(document(
                ConsentType.SERVICE_TERMS,
                "terms-v2",
                true,
                "terms-v1"
        ));
        given(consentDocumentQueryService.getCurrentDocuments()).willReturn(List.of(current));

        requiredConsentService.recordRequiredAgreements(member, Set.of(current.getId()));
        memberConsentRepository.flush();

        assertThat(memberConsentRepository
                .existsByMemberIdAndDocumentIdAndDecision(
                        member.getId(),
                        current.getId(),
                        MemberConsentDecision.AGREED
                )).isTrue();
    }

    @DisplayName("현재 필수 문서 동의를 기록하면 더 이상 동의 대상으로 반환하지 않는다")
    @Test
    void recordsPendingRequiredAgreements() {
        MemberProfile member = memberProfileRepository.save(member("pending-save"));
        ConsentDocument current = consentDocumentRepository.saveAndFlush(document(
                ConsentType.PRIVACY_PROCESSING,
                "privacy-v2",
                true
        ));
        given(consentDocumentQueryService.getCurrentDocuments()).willReturn(List.of(current));

        requiredConsentService.recordPendingRequiredAgreements(
                member.getId(),
                Set.of(current.getId())
        );
        memberConsentRepository.flush();

        assertThat(requiredConsentService.getPendingRequiredDocuments(member.getId()))
                .isEmpty();
        assertThat(memberConsentRepository
                .findAllByMemberIdOrderByDecidedAtAscIdAsc(member.getId()))
                .singleElement()
                .satisfies(consent -> {
                    assertThat(consent.getDocument()).isEqualTo(current);
                    assertThat(consent.getDecision()).isEqualTo(MemberConsentDecision.AGREED);
                });
    }

    @DisplayName("화면 조회 후 필수 문서 버전이 바뀌면 이전 문서 동의를 거부한다")
    @Test
    void rejectsStalePendingRequiredAgreement() {
        MemberProfile member = memberProfileRepository.save(member("pending-stale"));
        ConsentDocument old = consentDocumentRepository.saveAndFlush(document(
                ConsentType.SERVICE_TERMS,
                "terms-v1",
                true
        ));
        ConsentDocument current = consentDocumentRepository.saveAndFlush(document(
                ConsentType.SERVICE_TERMS,
                "terms-v2",
                true
        ));
        given(consentDocumentQueryService.getCurrentDocuments()).willReturn(List.of(current));

        assertThatThrownBy(() -> requiredConsentService.recordPendingRequiredAgreements(
                member.getId(),
                Set.of(old.getId())
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("현재 필수 개인정보 동의 문서가 누락되었거나 유효하지 않습니다.");
        assertThat(memberConsentRepository.count()).isZero();
    }

    @DisplayName("존재하지 않거나 탈퇴한 회원의 필수 동의 조회를 거부한다")
    @Test
    void rejectsPendingRequiredDocumentQueryForInactiveMember() {
        MemberProfile withdrawn = memberProfileRepository.save(member("pending-withdrawn"));
        withdrawn.withdraw(NOW);
        memberProfileRepository.flush();

        assertThatThrownBy(() -> requiredConsentService
                .getPendingRequiredDocuments(UUID.randomUUID()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("회원 정보를 찾을 수 없습니다.");
        assertThatThrownBy(() -> requiredConsentService
                .getPendingRequiredDocuments(withdrawn.getId()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("회원 정보를 찾을 수 없습니다.");
    }

    @DisplayName("존재하지 않는 회원의 필수 동의 저장을 거부한다")
    @Test
    void rejectsPendingRequiredAgreementForMissingMember() {
        assertThatThrownBy(() -> requiredConsentService
                .recordPendingRequiredAgreements(UUID.randomUUID(), Set.of(UUID.randomUUID())))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("회원 정보를 찾을 수 없습니다.");
    }

    @DisplayName("필수 동의 문서 ID에 null이 포함되면 저장을 거부한다")
    @Test
    void rejectsNullPendingRequiredDocumentId() {
        MemberProfile member = memberProfileRepository.save(member("pending-null"));
        Set<UUID> documentIds = new HashSet<>();
        documentIds.add(null);

        assertThatThrownBy(() -> requiredConsentService.recordPendingRequiredAgreements(
                member.getId(),
                documentIds
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("필수 동의 문서 ID에는 null을 포함할 수 없습니다.");
    }

    @DisplayName("현재 시행 중인 필수 문서가 없으면 필수 동의 조회를 닫힌 상태로 실패시킨다")
    @Test
    void pendingRequiredDocumentQueryFailsClosedWithoutCurrentDocuments() {
        MemberProfile member = memberProfileRepository.save(member("pending-no-document"));
        given(consentDocumentQueryService.getCurrentDocuments()).willReturn(List.of());

        assertThatThrownBy(() -> requiredConsentService
                .getPendingRequiredDocuments(member.getId()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("현재 시행 중인 필수 개인정보 동의 문서가 없습니다.");
    }

    private MemberProfile member(String externalId) {
        return MemberProfile.create(
                "google",
                externalId,
                null,
                null
        );
    }

    private ConsentDocument document(ConsentType type, String version, boolean required) {
        return document(type, version, required, required ? version : null);
    }

    private ConsentDocument document(
            ConsentType type,
            String version,
            boolean required,
            String existingMemberConfirmationVersion
    ) {
        return ConsentDocument.create(
                type,
                version,
                version,
                required,
                existingMemberConfirmationVersion,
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
