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
 * 회원 인증 및 회원가입 관련 로직을 처리하는 서비스 클래스.
 * <p>
 * 이 클래스는 주로 SSO(Single Sign-On) 시스템을 통해 회원을 조회하거나
 * 새로운 회원을 등록 및 관리하는 역할을 수행한다. 주요 동작으로는 회원 조회와 회원가입
 * 기능을 포함한다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final MemberProfileRepository memberProfileRepository;

    /**
     * SSO 제공자와 외부 계정 ID를 사용하여 활성 상태의 회원 정보를 조회한다.
     *
     * @param provider SSO 제공자의 이름 (예: "google", "facebook")
     * @param externalId SSO 제공자가 제공하는 외부 계정 ID
     * @return 활성 상태의 {@link MemberProfile} 객체를 포함하는 {@link Optional},
     *         해당 조건에 맞는 회원 정보가 없거나 비활성 상태일 경우 빈 {@code Optional}.
     */
    @Transactional(readOnly = true)
    public Optional<MemberProfile> findMember(String provider, String externalId) {
        return memberProfileRepository.findBySsoProviderAndSsoExternalId(provider, externalId)
                .filter(MemberProfile::isActive);
    }

    /**
     * 새로운 회원 프로필을 생성하거나 기존 비활성화된 프로필을 재활성화하여 회원가입을 처리한다.
     * SSO 제공자와 외부 계정 ID로 기존 회원 데이터를 조회하고, 기존 활성 회원이 존재하면 예외를 발생시킨다.
     *
     * @param provider SSO 제공자의 이름 (예: "google", "facebook")
     * @param account SSO 계정 정보 객체로, 외부 계정 ID와 이메일, 디스플레이 이름 등의 정보를 포함
     * @param profile 회원 프로필 정보 객체로, 사용자의 이름, 성별, 출생 연도를 포함
     * @return 생성되거나 재활성화된 {@link MemberProfile} 객체
     * @throws IllegalStateException 이미 가입된 활성화된 회원이 존재하는 경우 발생
     */
    @Transactional
    public MemberProfile signUp(String provider, SsoAccount account, MemberProfileCommand profile) {
        Optional<MemberProfile> existing = memberProfileRepository
                .findBySsoProviderAndSsoExternalId(provider, account.externalId());
        if (existing.isPresent()) {
            MemberProfile member = existing.get();
            if (!member.isActive()) {
                member.reactivate(account.email(), account.ssoDisplayName(), profile.name(), profile.gender(), profile.birthYear());
                log.info("Reactivated SSO member profile. provider={}, memberId={}", provider, member.getId());
                return member;
            }
            log.warn("Existing SSO member found during signup. provider={}, memberId={}", provider, member.getId());
            throw new IllegalStateException("이미 가입된 회원입니다.");
        }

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
