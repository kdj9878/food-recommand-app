package com.recommendfood.backend.member.internal.application;

import java.util.Set;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.recommendfood.backend.member.MemberDeletedEvent;
import com.recommendfood.backend.member.internal.domain.MemberProfile;
import com.recommendfood.backend.member.internal.domain.RefreshTokenRevocationReason;
import com.recommendfood.backend.member.internal.records.MemberProfileCommand;
import com.recommendfood.backend.member.internal.records.MemberRecommendationPreferencesCommand;
import com.recommendfood.backend.member.internal.repository.MemberProfileRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 회원 프로필 관련 비즈니스 로직을 처리하는 서비스 클래스.
 *
 * <p>이 클래스는 회원의 프로필 정보를 조회하거나, 특정 조건에 따라 프로필을 업데이트하는 역할을 한다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MemberService {

    private final MemberProfileRepository memberProfileRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final RefreshTokenService refreshTokenService;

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
        MemberProfile member = findMember(provider, externalId);
        member.updateProfile(profile.name(), profile.gender(), profile.birthYear());
        log.info("Updated member profile. provider={}, memberId={}", provider, member.getId());
        return member;
    }

    /**
     * 주어진 SSO 제공자와 외부 계정 ID에 해당하는 회원의 추천 선호 정보를 반환하는 메서드.
     *
     * @param provider SSO 제공자의 이름 (예: Google, Facebook 등)
     * @param externalId SSO 제공자가 제공한 외부 계정 ID
     * @return {@code MemberRecommendationPreferencesCommand} 추천받을 요리 유형 코드와 카테고리 코드를 포함한 추천 선호 정보 객체
     * @throws IllegalArgumentException 회원 정보를 찾을 수 없는 경우
     */
    @Transactional(readOnly = true)
    public MemberRecommendationPreferencesCommand getRecommendationPreferences(String provider, String externalId) {
        MemberProfile member = findMember(provider, externalId);
        return new MemberRecommendationPreferencesCommand(
                Set.copyOf(member.getRecommendationCuisineTypeCodes()),
                Set.copyOf(member.getRecommendationCategoryCodes())
        );
    }

    /**
     * 주어진 SSO 제공자 및 외부 계정 ID를 기반으로 회원의 추천 선호 정보를 업데이트하는 메서드.
     * <p>
     * 회원의 추천받을 요리 유형 코드와 카테고리 코드를 업데이트하고, 업데이트된 정보를 반환한다.
     *
     * @param provider SSO 제공자의 이름 (예: Google, Facebook 등)
     * @param externalId SSO 제공자의 외부 계정 ID
     * @param preferences 회원의 추천 선호 정보를 포함한 객체
     *        - 추천받을 요리 유형 코드 목록
     *        - 추천받을 카테고리 코드 목록
     * @return {@code MemberRecommendationPreferencesCommand} 업데이트된 추천 선호 정보 객체
     *         - 추천받을 요리 유형 코드 목록
     *         - 추천받을 카테고리 코드 목록
     * @throws IllegalArgumentException 주어진 SSO 제공자 및 외부 계정 ID에 해당하는 회원 정보를 찾을 수 없는 경우
     */
    @Transactional
    public MemberRecommendationPreferencesCommand updateRecommendationPreferences(
            String provider,
            String externalId,
            MemberRecommendationPreferencesCommand preferences
    ) {
        MemberProfile member = findMember(provider, externalId);
        Set<String> cuisineTypeCodes = preferences.cuisineTypeCodes() == null ? Set.of() : preferences.cuisineTypeCodes();
        Set<String> categoryCodes = preferences.categoryCodes() == null ? Set.of() : preferences.categoryCodes();
        member.updateRecommendationPreferences(cuisineTypeCodes, categoryCodes);
        log.info("Updated member recommendation preferences. provider={}, memberId={}, cuisineTypeCount={}, categoryCount={}",
                provider,
                member.getId(),
                cuisineTypeCodes.size(),
                categoryCodes.size()
        );
        return new MemberRecommendationPreferencesCommand(
                Set.copyOf(member.getRecommendationCuisineTypeCodes()),
                Set.copyOf(member.getRecommendationCategoryCodes())
        );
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
                    member.withdraw();
                    refreshTokenService.revokeAllForMember(member.getId(), RefreshTokenRevocationReason.ACCOUNT_DELETED);
                    eventPublisher.publishEvent(new MemberDeletedEvent(member.getId()));
                    log.info("Deleted member account. provider={}, memberId={}", provider, member.getId());
                });
    }

    /**
     * 주어진 SSO 제공자와 외부 계정 ID에 해당하는 회원 정보를 조회하는 메서드.
     * <p>
     * 회원 정보를 찾지 못할 경우 {@link IllegalArgumentException}을 발생시킨다.
     *
     * @param provider SSO 제공자의 이름 (예: Google, Facebook 등)
     * @param externalId SSO 제공자의 외부 계정 ID
     * @return {@code MemberProfile} 조회된 회원 프로필 객체
     * @throws IllegalArgumentException 해당 SSO 제공자와 외부 계정 ID에 해당하는 회원 정보를 찾지 못한 경우
     */
    private MemberProfile findMember(String provider, String externalId) {
        return memberProfileRepository
                .findBySsoProviderAndSsoExternalId(provider, externalId)
                .orElseThrow(() -> new IllegalArgumentException("회원 정보를 찾을 수 없습니다."));
    }
}
