package com.recommendfood.backend.member.internal.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.recommendfood.backend.member.internal.domain.MemberHistoryUsageConsent;

/**
 * 회원별 이력 활용 동의 상태를 저장하고 조회하는 Repository
 */
public interface MemberHistoryUsageConsentRepository
        extends JpaRepository<MemberHistoryUsageConsent, UUID> {
}
