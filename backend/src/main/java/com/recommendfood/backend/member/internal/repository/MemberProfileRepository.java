package com.recommendfood.backend.member.internal.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

import com.recommendfood.backend.member.internal.domain.MemberProfile;

public interface MemberProfileRepository extends JpaRepository<MemberProfile, UUID> {

    /**
     * 주어진 SSO 제공자와 외부 계정 ID를 기반으로 {@link MemberProfile} 엔티티를 조회한다.
     * <p>
     * 이 메서드는 특정 SSO 제공자 이름과 외부 계정 ID를 조합하여 데이터베이스에서
     * 일치하는 {@link MemberProfile}을 검색한다. 검색 결과는 {@code Optional}로 반환되며,
     * 값이 존재하지 않을 경우 빈 {@code Optional} 객체를 반환한다.
     *
     * @param ssoProvider {@code String} SSO 제공자의 이름 (예: Google, Facebook 등)
     * @param ssoExternalId {@code String} SSO 제공자에서 제공한 외부 계정 ID
     * @return {@code Optional<MemberProfile>} 조회된 회원 프로필 객체
     *         (멤버가 존재하지 않을 경우 빈 {@code Optional} 반환)
     */
    Optional<MemberProfile> findBySsoProviderAndSsoExternalId(String ssoProvider, String ssoExternalId);

    /**
     * 회원별 동의 상태 변경을 직렬화하기 위해 회원 행을 쓰기 잠금으로 조회한다.
     *
     * @param memberId 잠글 회원 ID
     * @return 조회된 회원 프로필
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select member from MemberProfile member where member.id = :memberId")
    Optional<MemberProfile> findByIdForUpdate(@Param("memberId") UUID memberId);
}
