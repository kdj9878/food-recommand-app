package com.recommendfood.batch.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.recommendfood.batch.entity.MemberHistoryUsageConsentView;

/**
 * 배치 처리 시점의 회원별 이력 활용 동의 상태를 조회한다.
 */
public interface MemberHistoryUsageConsentBatchRepository
        extends JpaRepository<MemberHistoryUsageConsentView, UUID> {

    /**
     * 회원이 현재 정책에 동의한 상태인지 확인한다.
     *
     * @param memberId 회원 식별자
     * @param state 확인할 동의 상태
     * @param policyVersion 현재 동의 정책 버전
     * @return 상태와 정책 버전이 모두 일치하면 {@code true}
     */
    boolean existsByMemberIdAndStateAndPolicyVersion(
            UUID memberId,
            String state,
            String policyVersion
    );
}
