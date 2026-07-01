package com.recommendfood.backend.member.internal.application;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.recommendfood.backend.member.MemberDeletedEvent;
import com.recommendfood.backend.member.internal.domain.MemberProfile;
import com.recommendfood.backend.member.internal.records.MemberProfileCommand;
import com.recommendfood.backend.member.internal.repository.MemberProfileRepository;

import lombok.RequiredArgsConstructor;

/**
 * 회원 프로필 관련 비즈니스 로직을 처리하는 서비스 클래스.
 *
 * <p>이 클래스는 회원의 프로필 정보를 조회하거나, 특정 조건에 따라 프로필을 업데이트하는 역할을 한다.
 */
@Service
@RequiredArgsConstructor
public class MemberService {

    private final MemberProfileRepository memberProfileRepository;
    private final ApplicationEventPublisher eventPublisher;

    /**
     * 주어진 SSO 제공자와 외부 계정 ID에 해당하는 회원 프로필을 업데이트하는 메서드.
     * <p>
     * 회원의 이름, 성별, 출생연도를 새로운 값으로 변경한다.
     *
     * @param provider SSO 제공자의 이름 (예: Google, Facebook 등)
     * @param externalId SSO 제공자의 외부 계정 ID
     * @param profile 업데이트할 회원의 이름, 성별, 출생연도를 포함한 프로필 정보 객체
     * @return {@code MemberProfile} 업데이트된 회원 프로필 객체
     * @throws IllegalArgumentException 해당 SSO 제공자와 외부 계정 ID에 해당하는 회원 정보가 없는 경우
     */
    @Transactional
    public MemberProfile updateProfile(String provider, String externalId, MemberProfileCommand profile) {
        MemberProfile member = memberProfileRepository
                .findBySsoProviderAndSsoExternalId(provider, externalId)
                .orElseThrow(() -> new IllegalArgumentException("회원 정보를 찾을 수 없습니다."));
        member.updateProfile(profile.name(), profile.gender(), profile.birthYear());
        return member;
    }

    /**
     * 주어진 SSO 제공자와 외부 계정 ID를 기반으로 사용자의 계정을 삭제하는 메서드.
     *
     * @param provider SSO 제공자의 이름
     * @param externalId SSO 제공자에서 제공한 외부 계정 ID
     */
    @Transactional
    public void deleteAccount(String provider, String externalId) {
        memberProfileRepository.findBySsoProviderAndSsoExternalId(provider, externalId)
                .ifPresent(member -> {
                    memberProfileRepository.delete(member);
                    eventPublisher.publishEvent(new MemberDeletedEvent(member.getId()));
                });
    }
}
