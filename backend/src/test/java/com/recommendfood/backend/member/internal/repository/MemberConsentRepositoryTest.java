package com.recommendfood.backend.member.internal.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;

import com.recommendfood.backend.member.internal.domain.ConsentDocument;
import com.recommendfood.backend.member.internal.domain.ConsentType;
import com.recommendfood.backend.member.internal.domain.MemberConsent;
import com.recommendfood.backend.member.internal.domain.MemberConsentDecision;
import com.recommendfood.backend.member.internal.domain.MemberProfile;

@DataJpaTest
class MemberConsentRepositoryTest {

    private static final Instant EFFECTIVE_AT = Instant.parse("2026-08-06T00:00:00Z");

    @Autowired
    private ConsentDocumentRepository documentRepository;

    @Autowired
    private MemberConsentRepository consentRepository;

    @Autowired
    private MemberProfileRepository memberRepository;

    @DisplayName("동의와 철회 결정을 덮어쓰지 않고 시간순 이력으로 저장한다")
    @Test
    void savesAppendOnlyDecisionHistoryInTimeOrder() {
        MemberProfile member = memberRepository.save(member("append-only"));
        ConsentDocument document = documentRepository.save(document("privacy-v2"));
        Instant agreedAt = EFFECTIVE_AT.plusSeconds(60);
        Instant declinedAt = EFFECTIVE_AT.plusSeconds(120);
        consentRepository.save(MemberConsent.record(
                member,
                document,
                MemberConsentDecision.AGREED,
                agreedAt
        ));
        consentRepository.saveAndFlush(MemberConsent.record(
                member,
                document,
                MemberConsentDecision.DECLINED,
                declinedAt
        ));

        assertThat(consentRepository
                .findAllByMemberIdOrderByDecidedAtAscIdAsc(member.getId()))
                .extracting(MemberConsent::getDecision)
                .containsExactly(
                        MemberConsentDecision.AGREED,
                        MemberConsentDecision.DECLINED
                );
    }

    @DisplayName("같은 유형과 버전의 동의 문서를 중복 저장할 수 없다")
    @Test
    void rejectsDuplicateDocumentTypeAndVersion() {
        documentRepository.saveAndFlush(document("privacy-v2"));

        assertThatThrownBy(() -> documentRepository.saveAndFlush(document("privacy-v2")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @DisplayName("회원별 동의 이력 조회는 다른 회원의 결정을 포함하지 않는다")
    @Test
    void findsDecisionHistoryOnlyForRequestedMember() {
        MemberProfile requestedMember = memberRepository.save(member("requested-member"));
        MemberProfile anotherMember = memberRepository.save(member("another-member"));
        ConsentDocument document = documentRepository.save(document("privacy-v3"));
        consentRepository.save(MemberConsent.record(
                requestedMember,
                document,
                MemberConsentDecision.AGREED,
                EFFECTIVE_AT.plusSeconds(60)
        ));
        consentRepository.saveAndFlush(MemberConsent.record(
                anotherMember,
                document,
                MemberConsentDecision.DECLINED,
                EFFECTIVE_AT.plusSeconds(120)
        ));

        assertThat(consentRepository.findAllByMemberIdOrderByDecidedAtAscIdAsc(
                requestedMember.getId()
        )).singleElement()
                .extracting(MemberConsent::getMember)
                .extracting(MemberProfile::getId)
                .isEqualTo(requestedMember.getId());
    }

    @DisplayName("동의 이력이 없는 회원 조회는 빈 목록을 반환한다")
    @Test
    void returnsEmptyHistoryForMemberWithoutDecision() {
        MemberProfile member = memberRepository.saveAndFlush(member("no-decision"));

        assertThat(consentRepository.findAllByMemberIdOrderByDecidedAtAscIdAsc(
                member.getId()
        )).isEmpty();
    }

    @DisplayName("회원과 문서 유형의 가장 최근 결정만 제한 조회한다")
    @Test
    void findsLatestDecisionByMemberAndType() {
        MemberProfile member = memberRepository.save(member("latest-decision"));
        ConsentDocument oldDocument = documentRepository.save(document("privacy-v1"));
        ConsentDocument currentDocument = documentRepository.save(document("privacy-v2"));
        consentRepository.save(MemberConsent.record(
                member,
                oldDocument,
                MemberConsentDecision.AGREED,
                EFFECTIVE_AT.plusSeconds(60)
        ));
        consentRepository.saveAndFlush(MemberConsent.record(
                member,
                currentDocument,
                MemberConsentDecision.DECLINED,
                EFFECTIVE_AT.plusSeconds(120)
        ));

        assertThat(consentRepository.findRecentByMemberIdAndType(
                member.getId(),
                ConsentType.HISTORY_USAGE,
                PageRequest.of(0, 1)
        )).singleElement().satisfies(consent -> {
            assertThat(consent.getDocument()).isEqualTo(currentDocument);
            assertThat(consent.getDecision()).isEqualTo(MemberConsentDecision.DECLINED);
        });
    }

    private MemberProfile member(String externalId) {
        return MemberProfile.create(
                "google",
                externalId,
                externalId + "@example.com",
                "Consent User",
                "회원",
                null,
                null
        );
    }

    private ConsentDocument document(String version) {
        return ConsentDocument.create(
                ConsentType.HISTORY_USAGE,
                version,
                "검색·행동 이력 활용",
                false,
                EFFECTIVE_AT,
                "https://meochuri.xyz/privacy/history-usage/" + version,
                "a".repeat(64),
                EFFECTIVE_AT.minusSeconds(1)
        );
    }
}
