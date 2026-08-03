package com.recommendfood.batch.entity;

import java.util.UUID;

import org.hibernate.annotations.Immutable;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 배치가 회원의 현재 이력 활용 동의 여부를 확인하기 위한 읽기 전용 매핑
 */
@Entity
@Immutable
@Table(name = "member_history_usage_consents")
@Getter
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
public class MemberHistoryUsageConsentView {

    /** 회원 식별자 */
    @Id
    @Column(name = "member_id", nullable = false, updatable = false)
    private UUID memberId;

    /** 현재 동의 상태 */
    @Column(nullable = false, updatable = false, length = 20)
    private String state;

    /** 회원이 동의한 정책 버전 */
    @Column(name = "policy_version", nullable = false, updatable = false, length = 50)
    private String policyVersion;
}
