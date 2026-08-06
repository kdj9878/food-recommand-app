package com.recommendfood.backend.member.internal.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.recommendfood.backend.member.internal.domain.MemberConsent;

/**
 * 회원의 버전별 동의·거부 결정 이력을 저장한다.
 *
 * <p>기존 결정을 갱신하지 않고 회원의 새 결정을 별도 행으로 추가한다.</p>
 */
public interface MemberConsentRepository extends JpaRepository<MemberConsent, UUID> {

    /**
     * 회원의 모든 결정을 서버 기록 시각과 식별자 순으로 조회한다.
     *
     * @param memberId 회원 식별자
     * @return 결정 시각과 식별자 오름차순으로 정렬된 동의 이력
     */
    List<MemberConsent> findAllByMemberIdOrderByDecidedAtAscIdAsc(UUID memberId);
}
