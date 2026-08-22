package com.recommendfood.backend.member.internal.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import com.recommendfood.backend.member.internal.domain.MemberRefreshToken;

/**
 * Refresh Token 해시, 토큰 패밀리 및 회원을 기준으로 로그인 세션을 조회하는 저장소입니다.
 *
 * <p>토큰 원문은 저장하지 않으며 rotation 경로에서만 비관적 쓰기 잠금을 사용합니다.</p>
 */
public interface MemberRefreshTokenRepository extends JpaRepository<MemberRefreshToken, UUID> {

    /**
     * 잠금 없이 Refresh Token 해시와 일치하는 세션을 조회합니다.
     *
     * @param tokenHash Refresh Token 원문의 SHA-256 해시
     * @return 일치하는 토큰 세션, 없으면 빈 값
     */
    Optional<MemberRefreshToken> findByTokenHash(String tokenHash);

    /**
     * rotation을 직렬화하기 위해 토큰 행을 비관적 쓰기 잠금으로 조회합니다.
     *
     * <p>새 Access Token 발급에 필요한 회원 정보도 같은 조회에서 초기화합니다.</p>
     *
     * @param tokenHash Refresh Token 원문의 SHA-256 해시
     * @return 잠긴 토큰 세션과 회원 정보, 없으면 빈 값
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select token
            from MemberRefreshToken token
            join fetch token.member
            where token.tokenHash = :tokenHash
            """)
    Optional<MemberRefreshToken> findByTokenHashForUpdate(@Param("tokenHash") String tokenHash);

    /**
     * 재사용 탐지 시 같은 패밀리의 모든 토큰을 일괄 폐기할 수 있도록 잠금 조회합니다.
     *
     * @param tokenFamilyId rotation 계보를 식별하는 토큰 패밀리 식별자
     * @return 해당 패밀리에 속하며 쓰기 잠금이 적용된 토큰 목록
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select token
            from MemberRefreshToken token
            where token.tokenFamilyId = :tokenFamilyId
            """)
    List<MemberRefreshToken> findAllByTokenFamilyIdForUpdate(@Param("tokenFamilyId") UUID tokenFamilyId);

    /**
     * 로그아웃 전체 처리나 계정 탈퇴 시 회원의 모든 토큰 세션을 조회합니다.
     *
     * @param memberId 토큰 소유 회원 식별자
     * @return 회원이 보유한 토큰 세션 목록
     */
    List<MemberRefreshToken> findAllByMemberId(UUID memberId);
}
