package com.recommendfood.backend.member.internal.application;

import java.time.Clock;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.recommendfood.backend.member.MemberDeletedEvent;
import com.recommendfood.backend.member.internal.domain.MemberProfile;
import com.recommendfood.backend.member.internal.domain.RefreshTokenRevocationReason;
import com.recommendfood.backend.member.internal.records.MemberProfileCommand;
import com.recommendfood.backend.member.internal.records.MemberRecommendationPreferencesCommand;
import com.recommendfood.backend.member.internal.repository.MemberHistoryUsageConsentRepository;
import com.recommendfood.backend.member.internal.repository.MemberConsentRepository;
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
    private final MemberHistoryUsageConsentRepository historyUsageConsentRepository;
    private final MemberConsentRepository memberConsentRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final RefreshTokenService refreshTokenService;
    private final AppleTokenRevocationService appleTokenRevocationService;
    private final Clock clock;

    /**
     * 주어진 회원 ID를 기반으로 회원 프로필을 조회하는 메서드.
     * <p>
     * 회원 ID에 해당하는 회원 프로필 객체를 반환한다.
     *
     * @param memberId 조회할 회원의 고유 ID
     * @return {@code MemberProfile} 조회된 회원 프로필 객체
     * @throws IllegalArgumentException 주어진 ID에 해당하는 회원 정보를 찾을 수 없는 경우
     */
    @Transactional(readOnly = true)
    public MemberProfile getProfile(UUID memberId) {
        return findMember(memberId);
    }

    /**
     * 주어진 회원 ID를 기반으로 회원 프로필을 업데이트하는 메서드.
     * <p>
     * 회원의 성별과 출생연도를 새로운 값으로 변경하고 업데이트된 회원 프로필 객체를 반환한다.
     *
     * @param memberId 업데이트할 회원의 고유 ID
     * @param profile 업데이트할 회원의 성별과 출생연도를 포함한 프로필 정보 객체
     * @return {@code MemberProfile} 업데이트된 회원 프로필 객체
     * @throws IllegalArgumentException 해당 회원 ID에 해당하는 회원 정보를 찾을 수 없는 경우
     */
    @Transactional
    public MemberProfile updateProfile(UUID memberId, MemberProfileCommand profile) {
        MemberProfile member = findMember(memberId);
        member.updateProfile(profile.gender(), profile.birthYear());
        log.info("회원 프로필을 수정했습니다. memberId={}", memberId);
        return member;
    }

    /**
     * 주어진 회원 ID를 기반으로 추천 선호 정보를 조회하는 메서드.
     * <p>
     * 회원의 추천 받을 요리 유형 코드와 카테고리 코드를 반환한다.
     *
     * @param memberId 조회할 회원의 고유 ID
     * @return {@code MemberRecommendationPreferencesCommand} 추천받을 요리 유형 코드와 카테고리 코드를 포함한 추천 선호 정보 객체
     * @throws IllegalArgumentException 회원 정보를 찾을 수 없는 경우
     */
    @Transactional(readOnly = true)
    public MemberRecommendationPreferencesCommand getRecommendationPreferences(UUID memberId) {
        MemberProfile member = findMember(memberId);
        return new MemberRecommendationPreferencesCommand(
                Set.copyOf(member.getRecommendationCuisineTypeCodes()),
                Set.copyOf(member.getRecommendationCategoryCodes())
        );
    }

    /**
     * 주어진 회원 ID를 기반으로 추천 선호 정보를 업데이트하는 메서드.
     *
     * <p>회원의 추천받을 요리 유형 코드와 카테고리 코드를 업데이트하고,
     * 업데이트된 추천 선호 정보 객체를 반환한다.</p>
     *
     * @param memberId 추천 선호 정보를 업데이트할 회원의 고유 ID
     * @param preferences 업데이트할 추천 선호 정보를 포함한 객체
     *        - 추천받을 요리 유형 코드 목록
     *        - 추천받을 카테고리 코드 목록
     *
     * @return {@code MemberRecommendationPreferencesCommand} 업데이트된 추천 선호 정보 객체
     *         - 추천받을 요리 유형 코드 목록
     *         - 추천받을 카테고리 코드 목록
     *
     * @throws IllegalArgumentException 주어진 회원 ID에 해당하는 회원 정보를 찾을 수 없는 경우
     */
    @Transactional
    public MemberRecommendationPreferencesCommand updateRecommendationPreferences(
            UUID memberId,
            MemberRecommendationPreferencesCommand preferences
    ) {
        MemberProfile member = findMember(memberId);
        Set<String> cuisineTypeCodes = preferences.cuisineTypeCodes() == null ? Set.of() : preferences.cuisineTypeCodes();
        Set<String> categoryCodes = preferences.categoryCodes() == null ? Set.of() : preferences.categoryCodes();
        member.updateRecommendationPreferences(cuisineTypeCodes, categoryCodes);
        return new MemberRecommendationPreferencesCommand(Set.copyOf(cuisineTypeCodes), Set.copyOf(categoryCodes));
    }

    /**
     * 주어진 회원 ID에 해당하는 사용자의 계정을 삭제하는 메서드.
     *
     * <p>삭제 처리 순서는 다음과 같다:</p>
     * <ol>
     *   <li>회원 ID에 해당하는 활성 상태의 회원 프로필을 조회한다.</li>
     *   <li>조회된 회원 프로필을 기반으로 탈퇴 처리를 수행한다.</li>
     * </ol>
     *
     * @param memberId 삭제할 대상 회원의 고유 ID
     * @throws IllegalArgumentException 주어진 회원 ID에 해당하는 회원 프로필이 존재하지 않거나
     *                                  회원이 활성 상태가 아닌 경우
     */
    @Transactional
    public void deleteAccount(UUID memberId) {
        MemberProfile member = findMember(memberId);
        withdraw(member);
    }

    /**
     * 검증된 Google 계정의 회원 데이터를 앱 재설치 없이 삭제한다.
     *
     * <p>호출자는 Google ID Token을 검증한 {@code sub}만 전달해야 한다.
     * 회원 행을 잠근 뒤 계정 연결을 다시 확인하며, 미가입·이미 탈퇴한 계정에는
     * 회원 생성이나 세션 발급 없이 같은 완료 결과를 제공한다.</p>
     *
     * @param verifiedExternalId 서버가 검증한 Google 계정 식별자
     */
    @Transactional
    public void deleteGoogleAccount(String verifiedExternalId) {
        memberProfileRepository.findBySsoIdentityForUpdate("google", verifiedExternalId)
                .filter(member -> member.isActive()
                        && "google".equals(member.getSsoProvider())
                        && verifiedExternalId.equals(member.getSsoExternalId()))
                .ifPresent(this::withdraw);
    }

    /**
     * 회원 계정을 탈퇴 처리하는 메서드.
     * <p>
     * 회원 계정 탈퇴 시 다음 작업을 수행한다:
     * <ul>
     *   <li>Apple credential이 있으면 비동기 철회 작업으로 옮긴다.</li>
     *   <li>회원 프로필을 탈퇴 처리한다.</li>
     *   <li>개인정보 동의 결정 이력을 삭제한다.</li>
     *   <li>검색·행동 이력 활용 동의 설정을 삭제한다.</li>
     *   <li>해당 회원과 연관된 모든 리프레시 토큰을 지정된 이유로 폐기한다.</li>
     *   <li>계정 삭제 이벤트를 발행하여 다른 시스템에 알린다.</li>
     *   <li>로그에 회원 계정 삭제 내역을 기록한다.</li>
     * </ul>
     *
     * @param member 탈퇴 처리할 회원의 프로필 객체
     */
    private void withdraw(MemberProfile member) {
        appleTokenRevocationService.scheduleForMember(member.getId());
        member.withdraw(Instant.now(clock));
        memberConsentRepository.deleteAllByMemberId(member.getId());
        historyUsageConsentRepository.deleteById(member.getId());
        refreshTokenService.revokeAllForMember(member.getId(), RefreshTokenRevocationReason.ACCOUNT_DELETED);
        eventPublisher.publishEvent(new MemberDeletedEvent(member.getId()));
        log.info("회원 계정을 삭제했습니다. memberId={}", member.getId());
    }

    /**
     * 주어진 회원 ID를 기반으로 활성 상태의 회원 프로필을 조회하는 메서드.
     * <p>
     * 회원 ID에 해당하는 프로필이 존재하지 않거나 활성 상태가 아닌 경우 예외를 발생시킨다.
     *
     * @param memberId 조회할 회원의 고유 ID
     * @return {@code MemberProfile} 조회된 활성 회원 프로필 객체
     * @throws IllegalArgumentException 주어진 ID에 해당하는 회원 정보를 찾을 수 없거나,
     *                                  회원이 활성 상태가 아닌 경우
     */
    private MemberProfile findMember(UUID memberId) {
        return memberProfileRepository.findById(memberId)
                .filter(MemberProfile::isActive)
                .orElseThrow(() -> new IllegalArgumentException("회원 정보를 찾을 수 없습니다."));
    }
}
