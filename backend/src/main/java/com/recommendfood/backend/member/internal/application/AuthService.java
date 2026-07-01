package com.recommendfood.backend.member.internal.application;

import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.recommendfood.backend.member.internal.domain.MemberProfile;
import com.recommendfood.backend.member.internal.records.MemberProfileCommand;
import com.recommendfood.backend.member.internal.records.SsoAccount;
import com.recommendfood.backend.member.internal.repository.MemberProfileRepository;

import lombok.RequiredArgsConstructor;

/**
 * 사용자 인증 및 계정 관리 기능을 제공하는 서비스 클래스.
 * <p>
 * 주요 기능:
 * - SSO 제공자와 외부 계정 ID를 사용해 회원 정보를 조회.
 * - 회원가입 처리.
 * - 사용자 계정 삭제 처리.
 */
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
     * 주어진 SSO 제공자, 외부 계정 정보, 회원 가입 정보를 기반으로 회원을 등록하거나
     * 이미 존재하는 회원의 정보를 업데이트한다.
     *
     * @param provider SSO 제공자의 이름
     * @param account 외부 계정 정보 (ex. 계정 ID, 이메일, 표시 이름)
     * @param profile 회원 가입에 필요한 추가 정보 (ex. 이름, 성별, 출생연도)
     * @return {@code MemberProfile} 생성되었거나 업데이트된 회원 프로필 객체
     */
    @Transactional
    public MemberProfile signUp(String provider, SsoAccount account, MemberProfileCommand profile) {
        return memberProfileRepository
                .findBySsoProviderAndSsoExternalId(provider, account.externalId())
                .map(member -> {
                    member.updateProfile(profile.name(), profile.gender(), profile.birthYear());
                    return member;
                })
                .orElseGet(() -> memberProfileRepository.save(MemberProfile.create(
                        provider,
                        account.externalId(),
                        account.email(),
                        account.ssoDisplayName(),
                        profile.name(),
                        profile.gender(),
                        profile.birthYear()
                )));
    }

}
