package com.recommendfood.backend.member.internal.application;

import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.recommendfood.backend.member.internal.domain.MemberProfile;
import com.recommendfood.backend.member.internal.records.MemberProfileCommand;
import com.recommendfood.backend.member.internal.records.SsoAccount;
import com.recommendfood.backend.member.internal.repository.MemberProfileRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 사용자 인증 및 계정 관리 기능을 제공하는 서비스 클래스.
 * <p>
 * 주요 기능:
 * - SSO 제공자와 외부 계정 ID를 사용해 회원 정보를 조회.
 * - 회원가입 처리.
 * - 사용자 계정 삭제 처리.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final MemberProfileRepository memberProfileRepository;

    /**
     * 제공된 SSO 제공자와 외부 계정 ID를 기반으로 회원 프로필을 조회한다.
     *
     * @param provider SSO 제공자의 이름
     * @param externalId SSO 제공자의 외부 계정 ID
     * @return {@code Optional<MemberProfile>} 조회된 회원 프로필을 감싼 Optional 객체
     */
    @Transactional(readOnly = true)
    public Optional<MemberProfile> findMember(String provider, String externalId) {
        return memberProfileRepository.findBySsoProviderAndSsoExternalId(provider, externalId);
    }

    /**
     * 회원가입을 처리하는 메서드.
     * <p>
     * 제공된 SSO 제공자와 외부 계정 정보를 기반으로 신규 회원 프로필을 생성하고 저장한다.
     * 이미 동일한 SSO 계정으로 가입된 회원이 있다면 예외를 발생시킨다.
     *
     * @param provider SSO 제공자의 이름 (예: Google, Facebook 등)
     * @param account 외부 SSO 계정 정보 객체. {@code SsoAccount}를 포함.
     * @param profile 신규 회원의 추가 회원 정보를 담은 객체. {@code MemberProfileCommand}를 포함.
     * @return {@code MemberProfile} 생성된 회원 프로필 객체
     * @throws IllegalStateException 동일한 SSO 계정으로 이미 가입된 회원이 있을 경우 발생
     */
    @Transactional
    public MemberProfile signUp(String provider, SsoAccount account, MemberProfileCommand profile) {
        memberProfileRepository
                .findBySsoProviderAndSsoExternalId(provider, account.externalId())
                .ifPresent(member -> {
                    log.warn("Existing SSO member found during signup. provider={}, memberId={}",
                            provider,
                            member.getId()
                    );
                    throw new IllegalStateException("이미 가입된 회원입니다.");
                });

        MemberProfile member = memberProfileRepository.save(MemberProfile.create(
                provider,
                account.externalId(),
                account.email(),
                account.ssoDisplayName(),
                profile.name(),
                profile.gender(),
                profile.birthYear()
        ));
        log.info("Created SSO member profile. provider={}, memberId={}", provider, member.getId());
        return member;
    }

}
