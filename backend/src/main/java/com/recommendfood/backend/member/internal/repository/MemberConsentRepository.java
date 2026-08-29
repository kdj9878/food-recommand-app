package com.recommendfood.backend.member.internal.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.recommendfood.backend.member.internal.domain.MemberConsent;
import com.recommendfood.backend.member.internal.domain.ConsentType;
import com.recommendfood.backend.member.internal.domain.MemberConsentDecision;

/**
 * 회원의 버전별 동의·거부 결정 이력을 저장한다.
 *
 * <p>기존 결정을 갱신하지 않고 회원의 새 결정을 별도 행으로 추가한다.</p>
 */
public interface MemberConsentRepository extends JpaRepository<MemberConsent, UUID> {

    /**
     * 회원이 정확한 문서 버전에 지정 결정을 남겼는지 확인
     *
     * @param memberId 회원 식별자
     * @param documentId 동의 문서 식별자
     * @param decision 확인할 결정
     * @return 일치하는 결정 이력 존재 여부
     */
    boolean existsByMemberIdAndDocumentIdAndDecision(
            UUID memberId,
            UUID documentId,
            MemberConsentDecision decision
    );

    /**
     * 회원이 문서 유형과 기존 회원 확인 정책 버전이 같은 문서에 동의했는지 확인한다.
     *
     * @param memberId 회원 식별자
     * @param type 문서 유형
     * @param confirmationVersion 기존 회원 확인 정책 버전
     * @return 같은 확인 정책 버전의 동의 이력이 있으면 {@code true}
     */
    @Query("""
            select (count(consent) > 0)
            from MemberConsent consent
            join consent.document document
            where consent.member.id = :memberId
              and document.type = :type
              and document.existingMemberConfirmationVersion = :confirmationVersion
              and consent.decision = com.recommendfood.backend.member.internal.domain.MemberConsentDecision.AGREED
            """)
    boolean existsAgreedExistingMemberConfirmation(
            @Param("memberId") UUID memberId,
            @Param("type") ConsentType type,
            @Param("confirmationVersion") String confirmationVersion
    );

    /**
     * 회원 탈퇴 시 해당 회원의 개인정보 동의 결정 이력을 모두 삭제한다.
     *
     * @param memberId 삭제할 동의 이력의 회원 식별자
     */
    void deleteAllByMemberId(UUID memberId);

    /**
     * 회원의 모든 결정을 서버 기록 시각과 식별자 순으로 조회한다.
     *
     * @param memberId 회원 식별자
     * @return 결정 시각과 식별자 오름차순으로 정렬된 동의 이력
     */
    List<MemberConsent> findAllByMemberIdOrderByDecidedAtAscIdAsc(UUID memberId);

    /**
     * 회원과 문서 유형에 해당하는 최근 결정을 지정한 개수만큼 조회한다.
     *
     * <p>문서 버전이 변경돼도 유형 전체에서 마지막 결정을 찾아 현재 문서와 비교할 수
     * 있도록 문서 ID가 아니라 문서 유형으로 조회한다.</p>
     *
     * @param memberId 회원 식별자
     * @param type 동의 문서 유형
     * @param pageable 최대 조회 개수
     * @return 결정 시각과 식별자 내림차순 결정 이력
     */
    @Query("""
            select consent
            from MemberConsent consent
            join fetch consent.document document
            where consent.member.id = :memberId
              and document.type = :type
            order by consent.decidedAt desc, consent.id desc
            """)
    List<MemberConsent> findRecentByMemberIdAndType(
            @Param("memberId") UUID memberId,
            @Param("type") ConsentType type,
            Pageable pageable
    );
}
