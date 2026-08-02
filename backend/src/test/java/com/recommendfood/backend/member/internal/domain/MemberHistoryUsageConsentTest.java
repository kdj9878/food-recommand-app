package com.recommendfood.backend.member.internal.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MemberHistoryUsageConsentTest {

    private static final UUID MEMBER_ID =
            UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final Instant AGREED_AT = Instant.parse("2026-08-01T00:00:00Z");

    @DisplayName("최초 동의는 정책 버전과 동의 시각을 저장한다")
    @Test
    void consentedCreatesConsentedState() {
        MemberHistoryUsageConsent consent =
                MemberHistoryUsageConsent.consented(MEMBER_ID, " privacy-v1 ", AGREED_AT);

        assertThat(consent.getMemberId()).isEqualTo(MEMBER_ID);
        assertThat(consent.getState()).isEqualTo(HistoryUsageConsentState.CONSENTED);
        assertThat(consent.getPolicyVersion()).isEqualTo("privacy-v1");
        assertThat(consent.getAgreedAt()).isEqualTo(AGREED_AT);
        assertThat(consent.getWithdrawnAt()).isNull();
        assertThat(consent.getUpdatedAt()).isEqualTo(AGREED_AT);
        assertThat(consent.isConsented()).isTrue();
    }

    @DisplayName("같은 정책에 대한 중복 동의는 최초 시각을 유지한다")
    @Test
    void consentPreservesTimeWhenAlreadyConsentedToSamePolicy() {
        MemberHistoryUsageConsent consent =
                MemberHistoryUsageConsent.consented(MEMBER_ID, "privacy-v1", AGREED_AT);

        consent.consent("privacy-v1", AGREED_AT.plusSeconds(60));

        assertThat(consent.getAgreedAt()).isEqualTo(AGREED_AT);
        assertThat(consent.getUpdatedAt()).isEqualTo(AGREED_AT);
    }

    @DisplayName("동의를 철회하면 철회 시각과 변경 시각을 기록한다")
    @Test
    void withdrawRecordsWithdrawnState() {
        MemberHistoryUsageConsent consent =
                MemberHistoryUsageConsent.consented(MEMBER_ID, "privacy-v1", AGREED_AT);
        Instant withdrawnAt = AGREED_AT.plusSeconds(60);

        consent.withdraw(withdrawnAt);

        assertThat(consent.getState()).isEqualTo(HistoryUsageConsentState.WITHDRAWN);
        assertThat(consent.getWithdrawnAt()).isEqualTo(withdrawnAt);
        assertThat(consent.getUpdatedAt()).isEqualTo(withdrawnAt);
        assertThat(consent.isConsented()).isFalse();
    }

    @DisplayName("중복 철회는 최초 철회 시각을 유지한다")
    @Test
    void withdrawPreservesFirstWithdrawalTime() {
        MemberHistoryUsageConsent consent =
                MemberHistoryUsageConsent.consented(MEMBER_ID, "privacy-v1", AGREED_AT);
        Instant firstWithdrawal = AGREED_AT.plusSeconds(60);
        consent.withdraw(firstWithdrawal);

        consent.withdraw(firstWithdrawal.plusSeconds(60));

        assertThat(consent.getWithdrawnAt()).isEqualTo(firstWithdrawal);
        assertThat(consent.getUpdatedAt()).isEqualTo(firstWithdrawal);
    }

    @DisplayName("철회 후 재동의하면 새 정책과 동의 시각을 적용한다")
    @Test
    void consentAfterWithdrawalAppliesNewAgreement() {
        MemberHistoryUsageConsent consent =
                MemberHistoryUsageConsent.consented(MEMBER_ID, "privacy-v1", AGREED_AT);
        consent.withdraw(AGREED_AT.plusSeconds(60));
        Instant renewedAt = AGREED_AT.plusSeconds(120);

        consent.consent("privacy-v2", renewedAt);

        assertThat(consent.getState()).isEqualTo(HistoryUsageConsentState.CONSENTED);
        assertThat(consent.getPolicyVersion()).isEqualTo("privacy-v2");
        assertThat(consent.getAgreedAt()).isEqualTo(renewedAt);
        assertThat(consent.getWithdrawnAt()).isNull();
        assertThat(consent.getUpdatedAt()).isEqualTo(renewedAt);
    }

    @DisplayName("마지막 변경 시각보다 빠른 시각으로 재동의할 수 없다")
    @Test
    void consentRejectsTimeBeforeLastChange() {
        MemberHistoryUsageConsent consent =
                MemberHistoryUsageConsent.consented(MEMBER_ID, "privacy-v1", AGREED_AT);
        consent.withdraw(AGREED_AT.plusSeconds(60));

        assertThatThrownBy(() -> consent.consent("privacy-v2", AGREED_AT.plusSeconds(30)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("재동의 시각은 마지막 변경 시각보다 빠를 수 없습니다.");
    }

    @DisplayName("동의 시각보다 빠른 시각으로 철회할 수 없다")
    @Test
    void withdrawRejectsTimeBeforeAgreement() {
        MemberHistoryUsageConsent consent =
                MemberHistoryUsageConsent.consented(MEMBER_ID, "privacy-v1", AGREED_AT);

        assertThatThrownBy(() -> consent.withdraw(AGREED_AT.minusSeconds(1)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("철회 시각은 동의 시각보다 빠를 수 없습니다.");
    }

    @DisplayName("동의 생성은 필수값과 정책 버전 길이를 검증한다")
    @Test
    void consentedValidatesRequiredValues() {
        assertThatThrownBy(() ->
                MemberHistoryUsageConsent.consented(null, "privacy-v1", AGREED_AT))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("회원 ID는 필수입니다.");
        assertThatThrownBy(() ->
                MemberHistoryUsageConsent.consented(MEMBER_ID, " ", AGREED_AT))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("동의 정책 버전은 필수입니다.");
        assertThatThrownBy(() ->
                MemberHistoryUsageConsent.consented(MEMBER_ID, "v".repeat(51), AGREED_AT))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("동의 정책 버전은 50자 이하여야 합니다.");
        assertThatThrownBy(() ->
                MemberHistoryUsageConsent.consented(MEMBER_ID, "privacy-v1", null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("동의 시각은 필수입니다.");
    }
}
