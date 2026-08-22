package com.recommendfood.backend.member.internal.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 회원별 검색·행동 이력 활용의 현재 동의 상태
 */
@Entity
@Table(name = "member_history_usage_consents")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MemberHistoryUsageConsent {

    /**
     * 동의 상태를 소유한 회원 ID
     */
    @Id
    @Column(name = "member_id", nullable = false, updatable = false)
    private UUID memberId;

    /**
     * 현재 동의 상태
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private HistoryUsageConsentState state;

    /**
     * 회원이 마지막으로 동의한 정책 버전
     */
    @Column(name = "policy_version", nullable = false, length = 50)
    private String policyVersion;

    /**
     * 마지막 동의 시각
     */
    @Column(name = "agreed_at", nullable = false)
    private Instant agreedAt;

    /**
     * 마지막 철회 시각
     */
    @Column(name = "withdrawn_at")
    private Instant withdrawnAt;

    /**
     * 현재 상태가 마지막으로 변경된 시각
     */
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /**
     * 최초 동의 상태를 생성한다.
     *
     * @param memberId 동의한 회원 ID
     * @param policyVersion 동의한 정책 버전
     * @param agreedAt 동의 시각
     * @return 동의 상태 엔티티
     */
    public static MemberHistoryUsageConsent consented(
            UUID memberId,
            String policyVersion,
            Instant agreedAt
    ) {
        MemberHistoryUsageConsent consent = new MemberHistoryUsageConsent();
        consent.memberId = Objects.requireNonNull(memberId, "회원 ID는 필수입니다.");
        consent.applyConsent(policyVersion, agreedAt);
        return consent;
    }

    /**
     * 최신 정책에 대한 동의 상태로 변경한다.
     *
     * <p>같은 정책에 이미 동의한 경우 최초 동의 시각을 유지한다. 철회 후 재동의하거나
     * 정책 버전이 변경되면 새 동의 시각을 기록하고 철회 시각을 제거한다.</p>
     *
     * @param policyVersion 동의한 정책 버전
     * @param agreedAt 동의 시각
     */
    public void consent(String policyVersion, Instant agreedAt) {
        String validatedPolicyVersion = validatePolicyVersion(policyVersion);
        Instant validatedAgreedAt = Objects.requireNonNull(agreedAt, "동의 시각은 필수입니다.");
        if (state == HistoryUsageConsentState.CONSENTED
                && this.policyVersion.equals(validatedPolicyVersion)) {
            return;
        }
        if (updatedAt != null && validatedAgreedAt.isBefore(updatedAt)) {
            throw new IllegalArgumentException("재동의 시각은 마지막 변경 시각보다 빠를 수 없습니다.");
        }
        applyConsent(validatedPolicyVersion, validatedAgreedAt);
    }

    /**
     * 현재 동의를 철회한다.
     *
     * <p>이미 철회된 상태에서는 최초 철회 시각을 유지한다.</p>
     *
     * @param withdrawnAt 철회 시각
     */
    public void withdraw(Instant withdrawnAt) {
        Instant validatedWithdrawnAt = Objects.requireNonNull(
                withdrawnAt,
                "철회 시각은 필수입니다."
        );
        if (state == HistoryUsageConsentState.WITHDRAWN) {
            return;
        }
        if (validatedWithdrawnAt.isBefore(agreedAt)) {
            throw new IllegalArgumentException("철회 시각은 동의 시각보다 빠를 수 없습니다.");
        }
        state = HistoryUsageConsentState.WITHDRAWN;
        this.withdrawnAt = validatedWithdrawnAt;
        updatedAt = validatedWithdrawnAt;
    }

    /**
     * 현재 이력 활용에 동의한 상태인지 확인한다.
     *
     * @return 동의 상태이면 {@code true}
     */
    public boolean isConsented() {
        return state == HistoryUsageConsentState.CONSENTED;
    }

    /**
     * 동의 정보와 변경 시각을 현재 상태에 반영한다.
     *
     * @param policyVersion 동의한 정책 버전
     * @param agreedAt 동의 시각
     */
    private void applyConsent(String policyVersion, Instant agreedAt) {
        this.policyVersion = validatePolicyVersion(policyVersion);
        this.agreedAt = Objects.requireNonNull(agreedAt, "동의 시각은 필수입니다.");
        state = HistoryUsageConsentState.CONSENTED;
        withdrawnAt = null;
        updatedAt = agreedAt;
    }

    /**
     * 정책 버전이 저장 가능한 값인지 검증한다.
     *
     * @param policyVersion 검증할 정책 버전
     * @return 앞뒤 공백을 제거한 정책 버전
     */
    private static String validatePolicyVersion(String policyVersion) {
        if (policyVersion == null || policyVersion.isBlank()) {
            throw new IllegalArgumentException("동의 정책 버전은 필수입니다.");
        }
        String trimmedPolicyVersion = policyVersion.trim();
        if (trimmedPolicyVersion.length() > 50) {
            throw new IllegalArgumentException("동의 정책 버전은 50자 이하여야 합니다.");
        }
        return trimmedPolicyVersion;
    }
}
