package com.recommendfood.backend.member.internal.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.recommendfood.backend.member.internal.domain.MemberHistoryUsageConsent;
import com.recommendfood.backend.member.internal.domain.ConsentDocument;
import com.recommendfood.backend.member.internal.domain.ConsentType;
import com.recommendfood.backend.member.internal.domain.MemberConsent;
import com.recommendfood.backend.member.internal.domain.MemberConsentDecision;
import com.recommendfood.backend.member.internal.domain.MemberProfile;
import com.recommendfood.backend.member.internal.domain.MemberStatus;
import com.recommendfood.backend.member.internal.repository.MemberHistoryUsageConsentRepository;
import com.recommendfood.backend.member.internal.repository.ConsentDocumentRepository;
import com.recommendfood.backend.member.internal.repository.MemberConsentRepository;
import com.recommendfood.backend.member.internal.repository.MemberProfileRepository;

@DataJpaTest
@Import(MemberService.class)
class MemberAccountDeletionIntegrationTest {

    private static final Instant AGREED_AT = Instant.parse("2026-08-03T00:00:00Z");

    @Autowired
    private MemberService memberService;

    @Autowired
    private MemberProfileRepository memberProfileRepository;

    @Autowired
    private MemberHistoryUsageConsentRepository consentRepository;

    @Autowired
    private ConsentDocumentRepository consentDocumentRepository;

    @Autowired
    private MemberConsentRepository memberConsentRepository;

    @MockitoBean
    private RefreshTokenService refreshTokenService;

    @MockitoBean
    private ApplicationEventPublisher eventPublisher;

    @MockitoBean
    private Clock clock;

    @DisplayName("회원 탈퇴 트랜잭션은 개인정보 동의 이력과 이력 활용 설정을 삭제한다")
    @Test
    void deleteAccountDeletesHistoryUsageConsent() {
        MemberProfile member = memberProfileRepository.saveAndFlush(MemberProfile.create(
                "google",
                "account-deletion-integration",
                "deletion@example.com",
                "회원",
                null,
                null
        ));
        consentRepository.saveAndFlush(MemberHistoryUsageConsent.consented(
                member.getId(),
                "privacy-v1",
                AGREED_AT
        ));
        ConsentDocument document = consentDocumentRepository.saveAndFlush(
                ConsentDocument.create(
                        ConsentType.SERVICE_TERMS,
                        "terms-deletion-v1",
                        "서비스 이용약관",
                        true,
                        AGREED_AT.minusSeconds(60),
                        "https://meochuri.xyz/terms/deletion-v1",
                        "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
                        AGREED_AT.minusSeconds(60)
                )
        );
        memberConsentRepository.saveAndFlush(MemberConsent.record(
                member,
                document,
                MemberConsentDecision.AGREED,
                AGREED_AT
        ));
        org.mockito.BDDMockito.given(clock.instant()).willReturn(AGREED_AT);

        memberService.deleteAccount(member.getId());
        consentRepository.flush();

        assertThat(consentRepository.findById(member.getId())).isEmpty();
        assertThat(memberConsentRepository
                .findAllByMemberIdOrderByDecidedAtAscIdAsc(member.getId()))
                .isEmpty();
        assertThat(member.getStatus()).isEqualTo(MemberStatus.WITHDRAWN);
        MemberProfile tombstone = memberProfileRepository.findById(member.getId()).orElseThrow();
        assertThat(tombstone.getStatus()).isEqualTo(MemberStatus.WITHDRAWN);
        assertThat(tombstone.getSsoProvider()).isNull();
        assertThat(tombstone.getSsoExternalId()).isNull();
        assertThat(tombstone.getEmail()).isNull();
        assertThat(tombstone.getName()).isNull();
        assertThat(tombstone.getGender()).isNull();
        assertThat(tombstone.getBirthYear()).isNull();
        assertThat(tombstone.getWithdrawnAt()).isEqualTo(AGREED_AT);

        MemberProfile rejoined = memberProfileRepository.saveAndFlush(MemberProfile.create(
                "google",
                "account-deletion-integration",
                "rejoined@example.com",
                "재가입",
                null,
                null
        ));
        assertThat(rejoined.getId()).isNotEqualTo(tombstone.getId());
        assertThat(rejoined.getStatus()).isEqualTo(MemberStatus.ACTIVE);
    }
}
