package com.recommendfood.backend.member.internal.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.recommendfood.backend.member.internal.domain.MemberHistoryUsageConsent;
import com.recommendfood.backend.member.internal.domain.MemberProfile;
import com.recommendfood.backend.member.internal.domain.MemberStatus;
import com.recommendfood.backend.member.internal.repository.MemberHistoryUsageConsentRepository;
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

    @MockitoBean
    private RefreshTokenService refreshTokenService;

    @MockitoBean
    private ApplicationEventPublisher eventPublisher;

    @DisplayName("회원 탈퇴 트랜잭션은 이력 활용 동의 설정을 삭제한다")
    @Test
    void deleteAccountDeletesHistoryUsageConsent() {
        MemberProfile member = memberProfileRepository.saveAndFlush(MemberProfile.create(
                "google",
                "account-deletion-integration",
                "deletion@example.com",
                "Deletion User",
                "회원",
                null,
                null
        ));
        consentRepository.saveAndFlush(MemberHistoryUsageConsent.consented(
                member.getId(),
                "privacy-v1",
                AGREED_AT
        ));

        memberService.deleteAccount(member.getId());
        consentRepository.flush();

        assertThat(consentRepository.findById(member.getId())).isEmpty();
        assertThat(member.getStatus()).isEqualTo(MemberStatus.WITHDRAWN);
        assertThat(memberProfileRepository.findById(member.getId()))
                .get()
                .extracting(MemberProfile::getStatus)
                .isEqualTo(MemberStatus.WITHDRAWN);
    }
}
