package com.recommendfood.backend.member.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.test.context.TestPropertySource;

import com.recommendfood.backend.member.HistoryUsageConsentStatus;
import com.recommendfood.backend.member.internal.domain.MemberHistoryUsageConsent;
import com.recommendfood.backend.member.internal.repository.MemberHistoryUsageConsentRepository;

@DataJpaTest
@Import(HistoryUsageConsentQueryService.class)
@EnableConfigurationProperties(HistoryUsageConsentProperties.class)
@TestPropertySource(properties = "app.privacy.history-usage-consent.policy-version=privacy-v1")
class HistoryUsageConsentQueryServiceTest {

    private static final UUID MEMBER_ID =
            UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final Instant AGREED_AT = Instant.parse("2026-08-01T00:00:00Z");

    @Autowired
    private MemberHistoryUsageConsentRepository consentRepository;

    @Autowired
    private HistoryUsageConsentQueryService consentQueryService;

    @DisplayName("동의 정보가 없으면 기본 미동의 상태를 반환한다")
    @Test
    void getConsentStatusReturnsNotConsentedWhenNoRecordExists() {
        HistoryUsageConsentStatus status = consentQueryService.getConsentStatus(MEMBER_ID);

        assertThat(status.consented()).isFalse();
        assertThat(status.policyVersion()).isNull();
        assertThat(status.currentPolicyVersion()).isEqualTo("privacy-v1");
        assertThat(status.agreedAt()).isNull();
        assertThat(status.withdrawnAt()).isNull();
        assertThat(status.updatedAt()).isNull();
        assertThat(consentQueryService.hasConsent(MEMBER_ID)).isFalse();
    }

    @DisplayName("저장된 현재 동의 상태를 공개 조회 모델로 반환한다")
    @Test
    void getConsentStatusReturnsStoredConsent() {
        consentRepository.saveAndFlush(
                MemberHistoryUsageConsent.consented(MEMBER_ID, "privacy-v1", AGREED_AT)
        );

        HistoryUsageConsentStatus status = consentQueryService.getConsentStatus(MEMBER_ID);

        assertThat(status.consented()).isTrue();
        assertThat(status.policyVersion()).isEqualTo("privacy-v1");
        assertThat(status.currentPolicyVersion()).isEqualTo("privacy-v1");
        assertThat(status.agreedAt()).isEqualTo(AGREED_AT);
        assertThat(status.withdrawnAt()).isNull();
        assertThat(status.updatedAt()).isEqualTo(AGREED_AT);
        assertThat(consentQueryService.hasConsent(MEMBER_ID)).isTrue();
    }

    @DisplayName("철회된 동의 상태와 철회 시각을 반환한다")
    @Test
    void getConsentStatusReturnsWithdrawnConsent() {
        MemberHistoryUsageConsent consent =
                MemberHistoryUsageConsent.consented(MEMBER_ID, "privacy-v1", AGREED_AT);
        Instant withdrawnAt = AGREED_AT.plusSeconds(60);
        consent.withdraw(withdrawnAt);
        consentRepository.saveAndFlush(consent);

        HistoryUsageConsentStatus status = consentQueryService.getConsentStatus(MEMBER_ID);

        assertThat(status.consented()).isFalse();
        assertThat(status.policyVersion()).isEqualTo("privacy-v1");
        assertThat(status.currentPolicyVersion()).isEqualTo("privacy-v1");
        assertThat(status.agreedAt()).isEqualTo(AGREED_AT);
        assertThat(status.withdrawnAt()).isEqualTo(withdrawnAt);
        assertThat(status.updatedAt()).isEqualTo(withdrawnAt);
    }

    @DisplayName("회원 ID 없이 동의 상태를 조회할 수 없다")
    @Test
    void getConsentStatusRejectsNullMemberId() {
        assertThatThrownBy(() -> consentQueryService.getConsentStatus(null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("회원 ID는 필수입니다.");
    }

    @DisplayName("이전 정책에 동의한 상태는 현재 정책에 대한 미동의로 반환한다")
    @Test
    void getConsentStatusTreatsOldPolicyAsNotConsented() {
        consentRepository.saveAndFlush(
                MemberHistoryUsageConsent.consented(MEMBER_ID, "privacy-v0", AGREED_AT)
        );

        HistoryUsageConsentStatus status = consentQueryService.getConsentStatus(MEMBER_ID);

        assertThat(status.consented()).isFalse();
        assertThat(status.policyVersion()).isEqualTo("privacy-v0");
        assertThat(status.currentPolicyVersion()).isEqualTo("privacy-v1");
    }
}
