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
     * 회원과 동의 행을 잠그고 현재 정책 동의 여부를 최신 DB 값으로 읽는다.
     *
     * <p>MySQL locking read로 기존 Repeatable Read snapshot과 영속성 컨텍스트의
     * 오래된 상태를 사용하지 않는다. 동의 행이 없는 경우에도 회원 행 잠금은 유지한다.</p>
     *
     * @param memberId 이력을 기록할 회원 ID
     * @param policyVersion 현재 동의 정책 버전
     * @return 활성 회원의 현재 정책 동의는 1, 그 외는 0. 회원이 없으면 빈 값
     */
    @Query(value = """
            select case when profile.status = 'ACTIVE'
                          and consent.state = 'CONSENTED'
                          and consent.policy_version = :policyVersion
                        then 1 else 0 end
            from member_profiles profile
            left join member_history_usage_consents consent on consent.member_id = profile.id
            where profile.id = :memberId
            for update
            """, nativeQuery = true)
    Optional<Integer> findHistoryUsageConsentForUpdate(
            @Param("memberId") UUID memberId,
            @Param("policyVersion") String policyVersion
    );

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
     * 외부 삭제 요청의 계정 조회와 탈퇴를 하나의 쓰기 잠금 안에서 수행한다.
     *
     * @param provider 서버가 검증한 SSO 제공자
     * @param externalId 서버가 검증한 외부 계정 식별자
     * @return 잠근 회원 또는 미가입·이미 연결이 제거된 계정의 빈 값
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select member from MemberProfile member where member.ssoProvider = :provider and member.ssoExternalId = :externalId")
    Optional<MemberProfile> findBySsoIdentityForUpdate(@Param("provider") String provider,
                                                     @Param("externalId") String externalId);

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
