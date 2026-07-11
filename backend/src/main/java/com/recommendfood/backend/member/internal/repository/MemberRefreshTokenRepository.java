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

public interface MemberRefreshTokenRepository extends JpaRepository<MemberRefreshToken, UUID> {
    Optional<MemberRefreshToken> findByTokenHash(String tokenHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select token
            from MemberRefreshToken token
            join fetch token.member
            where token.tokenHash = :tokenHash
            """)
    Optional<MemberRefreshToken> findByTokenHashForUpdate(@Param("tokenHash") String tokenHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select token
            from MemberRefreshToken token
            where token.tokenFamilyId = :tokenFamilyId
            """)
    List<MemberRefreshToken> findAllByTokenFamilyIdForUpdate(@Param("tokenFamilyId") UUID tokenFamilyId);

    List<MemberRefreshToken> findAllByMemberId(UUID memberId);
}
