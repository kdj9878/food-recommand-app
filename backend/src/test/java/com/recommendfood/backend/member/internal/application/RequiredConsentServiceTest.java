package com.recommendfood.backend.member.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.List;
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
import org.springframework.test.util.ReflectionTestUtils;

import com.recommendfood.backend.member.internal.domain.ConsentDocument;
import com.recommendfood.backend.member.internal.domain.ConsentType;
import com.recommendfood.backend.member.internal.domain.MemberConsent;
import com.recommendfood.backend.member.internal.domain.MemberConsentDecision;
import com.recommendfood.backend.member.internal.domain.MemberProfile;
import com.recommendfood.backend.member.internal.repository.ConsentDocumentRepository;
import com.recommendfood.backend.member.internal.repository.MemberConsentRepository;
import com.recommendfood.backend.member.internal.repository.MemberProfileRepository;

@DataJpaTest
@Import({RequiredConsentService.class, ConsentDocumentPresentationService.class, RequiredConsentServiceTest.ClockConfig.class})
class RequiredConsentServiceTest {
    @Autowired
    private org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager entityManager;

    @Test
    void japaneseAgreementPreservesPolicyAndRecordsImmutablePresentation() {
        var member = memberProfileRepository.save(member("ja-agreement"));
        var document = consentDocumentRepository.saveAndFlush(document(ConsentType.SERVICE_TERMS, "ja-v1", true));
        var translation = entityManager.persistAndFlush(com.recommendfood.backend.support.ConsentTranslationFixture.japanese(document, NOW));
        given(consentDocumentQueryService.getCurrentDocuments()).willReturn(List.of(document));
        requiredConsentService.recordRequiredDecisions(member, Set.of(document.getId()), com.recommendfood.common.localization.ContentLanguage.JAPANESE);
        var stored = memberConsentRepository.findAll().getFirst();
        assertThat(stored.getDocument().getId()).isEqualTo(document.getId());
        assertThat(stored.getPresentationLocale()).isEqualTo("ja");
        assertThat(stored.getTranslation().getId()).isEqualTo(translation.getId());
        assertThat(requiredConsentService.getPendingRequiredDocuments(member.getId())).isEmpty();
    }

    @Test
    void japaneseReconsentRecordsPresentationOnlyForPendingPolicies() {
        var member = memberProfileRepository.save(member("ja-reconsent"));
        var document = consentDocumentRepository.saveAndFlush(document(ConsentType.SERVICE_TERMS, "ja-reconsent-v1", true));
        var translation = entityManager.persistAndFlush(com.recommendfood.backend.support.ConsentTranslationFixture.japanese(document, NOW));
        given(consentDocumentQueryService.getCurrentDocuments()).willReturn(List.of(document));
        requiredConsentService.recordPendingRequiredDecisions(member.getId(), Set.of(document.getId()), com.recommendfood.common.localization.ContentLanguage.JAPANESE);
        assertThat(memberConsentRepository.findAll().getFirst().getTranslation().getId()).isEqualTo(translation.getId());
        assertThat(requiredConsentService.getPendingRequiredDocuments(member.getId())).isEmpty();
    }

    @Test
    void missingJapanesePresentationBlocksRequiredConsentWithoutRecordingDecision() {
        var member = memberProfileRepository.save(member("ja-missing"));
        var document = consentDocumentRepository.saveAndFlush(document(ConsentType.SERVICE_TERMS, "ja-missing-v1", true));
        given(consentDocumentQueryService.getCurrentDocuments()).willReturn(List.of(document));
        assertThatThrownBy(() -> requiredConsentService.recordPendingRequiredDecisions(member.getId(), Set.of(document.getId()),
                com.recommendfood.common.localization.ContentLanguage.JAPANESE))
                .isInstanceOf(com.recommendfood.backend.common.localization.ContentLanguageUnavailableException.class);
        assertThat(memberConsentRepository.count()).isZero();
    }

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
    void recordRequiredDecisionsSavesEveryCurrentRequiredDocument() {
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

        requiredConsentService.recordRequiredDecisions(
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
    void recordRequiredDecisionsRejectsMissingRequiredDocument() {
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

        assertThatThrownBy(() -> requiredConsentService.recordRequiredDecisions(
                member,
                Set.of(terms.getId())
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("현재 필수 확인 문서가 누락되었거나 유효하지 않습니다.");

        assertThat(memberConsentRepository.count()).isZero();
    }

    @DisplayName("구버전 또는 알 수 없는 문서 ID가 포함되면 요청을 거부한다")
    @Test
    void recordRequiredDecisionsRejectsNonCurrentDocumentId() {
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

        assertThatThrownBy(() -> requiredConsentService.recordRequiredDecisions(
                member,
                Set.of(old.getId())
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("현재 필수 확인 문서가 누락되었거나 유효하지 않습니다.");

        assertThat(memberConsentRepository.count()).isZero();
    }

    @DisplayName("현재 시행 중인 필수 문서가 없으면 회원가입을 닫힌 상태로 실패시킨다")
    @Test
    void recordRequiredDecisionsFailsClosedWhenRequiredDocumentsAreNotConfigured() {
        MemberProfile member = memberProfileRepository.save(member("no-required-document"));
        given(consentDocumentQueryService.getCurrentDocuments()).willReturn(List.of());

        assertThatThrownBy(() -> requiredConsentService.recordRequiredDecisions(
                member,
                Set.of()
        ))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("현재 시행 중인 필수 확인 문서가 없습니다.");

        assertThat(memberConsentRepository.count()).isZero();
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

        requiredConsentService.recordRequiredDecisions(member, Set.of(current.getId()));
        memberConsentRepository.flush();

        assertThat(memberConsentRepository
                .existsByMemberIdAndDocumentIdAndDecision(
                        member.getId(),
                        current.getId(),
                        MemberConsentDecision.AGREED
                )).isTrue();
    }

    @DisplayName("새 확인 정책 버전의 현재 필수 문서를 기존 회원 재동의 대상으로 반환한다")
    @Test
    void getsCurrentMaterialChangeForExistingMember() {
        MemberProfile member = memberProfileRepository.save(member("pending-material"));
        ConsentDocument current = consentDocumentRepository.saveAndFlush(document(
                ConsentType.SERVICE_TERMS,
                "terms-v2",
                true
        ));
        given(consentDocumentQueryService.getCurrentDocuments()).willReturn(List.of(current));

        assertThat(requiredConsentService.getPendingRequiredDocuments(member.getId()))
                .containsExactly(current);
        assertThat(requiredConsentService.hasPendingRequiredDocuments(member.getId())).isTrue();
    }

    @DisplayName("확인 전용 처리방침의 새 버전은 기존 회원 재동의를 차단하지 않는다")
    @Test
    void excludesNoticeOnlyPrivacyRevisionFromExistingMemberConfirmation() {
        MemberProfile member = memberProfileRepository.save(member("privacy-notice-only"));
        ConsentDocument privacy = document(ConsentType.PRIVACY_PROCESSING, "2026-12-15", true);
        // Flyway가 등록하는 확인 전용 문서의 null 정책 재현
        ReflectionTestUtils.setField(privacy, "existingMemberConfirmationVersion", null);
        consentDocumentRepository.saveAndFlush(privacy);
        given(consentDocumentQueryService.getCurrentDocuments()).willReturn(List.of(privacy));

        assertThat(requiredConsentService.getPendingRequiredDocuments(member.getId())).isEmpty();
        assertThat(requiredConsentService.hasPendingRequiredDocuments(member.getId())).isFalse();
        assertThat(memberConsentRepository.count()).isZero();
    }

    @DisplayName("가입·재동의 제출 목록의 null 문서 ID를 결정 저장 전에 거부한다")
    @Test
    void rejectsNullDocumentIdsWithoutRecordingDecisions() {
        MemberProfile member = memberProfileRepository.save(member("null-document-id"));
        Set<UUID> documentIds = new HashSet<>();
        documentIds.add(null);

        assertThatThrownBy(() -> requiredConsentService.recordRequiredDecisions(member, documentIds))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("필수 문서 ID에는 null을 포함할 수 없습니다.");
        assertThatThrownBy(() -> requiredConsentService.recordPendingRequiredDecisions(member.getId(), documentIds))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("재동의 문서 ID에는 null을 포함할 수 없습니다.");
        assertThat(memberConsentRepository.count()).isZero();
    }

    @DisplayName("같은 확인 정책 버전의 이전 문서 동의가 있으면 단순 개정본은 재동의에서 제외한다")
    @Test
    void excludesNoticeOnlyRevisionWithMatchingConfirmation() {
        MemberProfile member = memberProfileRepository.save(member("notice-revision"));
        ConsentDocument previous = consentDocumentRepository.saveAndFlush(document(
                ConsentType.SERVICE_TERMS,
                "terms-v1",
                true
        ));
        memberConsentRepository.saveAndFlush(MemberConsent.record(
                member,
                previous,
                MemberConsentDecision.AGREED,
                NOW.minusSeconds(30)
        ));
        ConsentDocument current = consentDocumentRepository.saveAndFlush(document(
                ConsentType.SERVICE_TERMS,
                "terms-v1.1",
                true,
                "terms-v1"
        ));
        given(consentDocumentQueryService.getCurrentDocuments()).willReturn(List.of(current));

        assertThat(requiredConsentService.getPendingRequiredDocuments(member.getId()))
                .isEmpty();
    }

    @DisplayName("현재 재동의 대상 전체를 제출하면 새 결정 이력을 저장한다")
    @Test
    void recordsPendingRequiredDecisions() {
        MemberProfile member = memberProfileRepository.save(member("record-pending"));
        ConsentDocument current = consentDocumentRepository.saveAndFlush(document(
                ConsentType.SERVICE_TERMS,
                "terms-v2",
                true
        ));
        given(consentDocumentQueryService.getCurrentDocuments()).willReturn(List.of(current));

        requiredConsentService.recordPendingRequiredDecisions(
                member.getId(),
                Set.of(current.getId())
        );
        memberConsentRepository.flush();

        assertThat(requiredConsentService.getPendingRequiredDocuments(member.getId()))
                .isEmpty();
        assertThat(memberConsentRepository
                .existsByMemberIdAndDocumentIdAndDecision(
                        member.getId(),
                        current.getId(),
                        MemberConsentDecision.AGREED
                )).isTrue();
    }

    @DisplayName("재동의 조회 후 대상이 바뀌면 오래된 문서 ID 저장을 거부한다")
    @Test
    void rejectsStalePendingRequiredDecision() {
        MemberProfile member = memberProfileRepository.save(member("stale-pending"));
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

        assertThatThrownBy(() -> requiredConsentService.recordPendingRequiredDecisions(
                member.getId(),
                Set.of(old.getId())
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("현재 재동의 문서가 누락되었거나 유효하지 않습니다.");
        assertThat(memberConsentRepository.count()).isZero();
    }

    @DisplayName("존재하지 않거나 탈퇴한 회원의 재동의 조회와 저장을 거부한다")
    @Test
    void rejectsRequiredReconsentForInactiveMember() {
        MemberProfile withdrawn = memberProfileRepository.save(member("withdrawn-reconsent"));
        withdrawn.withdraw(NOW);
        memberProfileRepository.flush();

        assertThatThrownBy(() -> requiredConsentService
                .getPendingRequiredDocuments(UUID.randomUUID()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("회원 정보를 찾을 수 없습니다.");
        assertThatThrownBy(() -> requiredConsentService.recordPendingRequiredDecisions(
                withdrawn.getId(),
                Set.of(UUID.randomUUID())
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("회원 정보를 찾을 수 없습니다.");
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
