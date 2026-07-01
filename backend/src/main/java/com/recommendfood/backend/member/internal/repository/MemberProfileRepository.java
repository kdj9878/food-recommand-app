package com.recommendfood.backend.member.internal.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.recommendfood.backend.member.internal.domain.MemberProfile;

public interface MemberProfileRepository extends JpaRepository<MemberProfile, UUID> {

    /**
     * 주어진 SSO 제공자와 SSO 외부 계정 ID를 기반으로 회원 프로필을 조회한다.
     *
     * @param ssoProvider SSO 제공자의 이름
     * @param ssoExternalId SSO 제공자의 외부 계정 ID
     * @return {@code Optional<MemberProfile>} 조회된 회원 프로필을 감싼 Optional 객체
     */
    Optional<MemberProfile> findBySsoProviderAndSsoExternalId(String ssoProvider, String ssoExternalId);
}
