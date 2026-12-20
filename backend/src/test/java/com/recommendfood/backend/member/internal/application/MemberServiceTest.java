package com.recommendfood.backend.member.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import com.recommendfood.backend.member.MemberDeletedEvent;
import com.recommendfood.backend.member.internal.domain.MemberProfile;
import com.recommendfood.backend.member.internal.domain.MemberStatus;
import com.recommendfood.backend.member.internal.domain.RefreshTokenRevocationReason;
import com.recommendfood.backend.member.internal.records.MemberProfileCommand;
import com.recommendfood.backend.member.internal.records.MemberRecommendationPreferencesCommand;
import com.recommendfood.backend.member.internal.repository.MemberHistoryUsageConsentRepository;
import com.recommendfood.backend.member.internal.repository.MemberConsentRepository;
import com.recommendfood.backend.member.internal.repository.MemberProfileRepository;

@ExtendWith(MockitoExtension.class)
class MemberServiceTest {
    private static final UUID MEMBER_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final Instant WITHDRAWN_AT = Instant.parse("2026-08-11T00:00:00Z");

    @Mock
    private MemberProfileRepository memberProfileRepository;

    @Mock
    private MemberHistoryUsageConsentRepository historyUsageConsentRepository;

    @Mock
    private MemberConsentRepository memberConsentRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private RefreshTokenService refreshTokenService;

    @Mock
    private AppleTokenRevocationService appleTokenRevocationService;

    @Mock
    private Clock clock;

    @InjectMocks
    private MemberService memberService;

    @DisplayName("프로필 수정은 JWT 회원 ID로 프로필 정보를 갱신한다")
    @Test
    void updateProfileUpdatesExistingMember() {
        MemberProfile member = memberProfile();
        given(memberProfileRepository.findById(MEMBER_ID)).willReturn(Optional.of(member));

        MemberProfile result = memberService.updateProfile(
                MEMBER_ID,
                new MemberProfileCommand("M", 1990)
        );

        assertThat(result).isSameAs(member);
        assertThat(member.getGender()).isEqualTo("M");
        assertThat(member.getBirthYear()).isEqualTo(1990);
    }

    @DisplayName("프로필 수정 대상 회원이 없으면 예외를 던진다")
    @Test
    void updateProfileThrowsExceptionWhenMemberDoesNotExist() {
        given(memberProfileRepository.findById(MEMBER_ID)).willReturn(Optional.empty());

        assertThatThrownBy(() -> memberService.updateProfile(
                MEMBER_ID,
                new MemberProfileCommand("M", 1990)
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("회원 정보를 찾을 수 없습니다.");
    }

    @DisplayName("추천 선호도 조회는 저장된 요리 유형과 카테고리 코드를 반환한다")
    @Test
    void getRecommendationPreferencesReturnsStoredCodes() {
        MemberProfile member = memberProfile();
        member.updateRecommendationPreferences(Set.of("KR", "JP"), Set.of("SOUP"));
        given(memberProfileRepository.findById(MEMBER_ID)).willReturn(Optional.of(member));

        MemberRecommendationPreferencesCommand result =
                memberService.getRecommendationPreferences(MEMBER_ID);

        assertThat(result.cuisineTypeCodes()).containsExactlyInAnyOrder("KR", "JP");
        assertThat(result.categoryCodes()).containsExactly("SOUP");
    }

    @DisplayName("추천 선호도 수정에서 null 코드는 빈 집합으로 처리한다")
    @Test
    void updateRecommendationPreferencesTreatsNullCodesAsEmptySets() {
        MemberProfile member = memberProfile();
        member.updateRecommendationPreferences(Set.of("KR"), Set.of("SOUP"));
        given(memberProfileRepository.findById(MEMBER_ID)).willReturn(Optional.of(member));

        MemberRecommendationPreferencesCommand result = memberService.updateRecommendationPreferences(
                MEMBER_ID,
                new MemberRecommendationPreferencesCommand(null, null)
        );

        assertThat(result.cuisineTypeCodes()).isEmpty();
        assertThat(result.categoryCodes()).isEmpty();
        assertThat(member.getRecommendationCuisineTypeCodes()).isEmpty();
        assertThat(member.getRecommendationCategoryCodes()).isEmpty();
    }

    @DisplayName("계정 삭제 대상 회원이 있으면 탈퇴 상태로 변경하고 토큰 폐기 및 이벤트를 발행한다")
    @Test
    void deleteAccountDeletesMemberAndPublishesEvent() {
        MemberProfile member = memberProfile();
        member.updateRecommendationPreferences(Set.of("KR", "JP"), Set.of("SOUP"));
        given(memberProfileRepository.findById(MEMBER_ID)).willReturn(Optional.of(member));
        given(clock.instant()).willReturn(WITHDRAWN_AT);

        memberService.deleteAccount(MEMBER_ID);

        assertThat(member.getStatus()).isEqualTo(MemberStatus.WITHDRAWN);
        assertThat(member.getRecommendationCuisineTypeCodes()).isEmpty();
        assertThat(member.getRecommendationCategoryCodes()).isEmpty();
        assertThat(member.getGender()).isNull();
        assertThat(member.getBirthYear()).isNull();
        assertThat(member.getSsoProvider()).isNull();
        assertThat(member.getSsoExternalId()).isNull();
        assertThat(member.getWithdrawnAt()).isEqualTo(WITHDRAWN_AT);
        verify(memberProfileRepository, never()).delete(any());
        verify(memberConsentRepository).deleteAllByMemberId(member.getId());
        verify(historyUsageConsentRepository).deleteById(member.getId());
        verify(refreshTokenService).revokeAllForMember(member.getId(), RefreshTokenRevocationReason.ACCOUNT_DELETED);
        verify(appleTokenRevocationService).scheduleForMember(member.getId());
        ArgumentCaptor<MemberDeletedEvent> eventCaptor = ArgumentCaptor.forClass(MemberDeletedEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getValue().memberId()).isEqualTo(member.getId());
    }

    @DisplayName("계정 삭제 대상 회원이 없으면 예외를 던진다")
    @Test
    void deleteAccountDoesNothingWhenMemberDoesNotExist() {
        given(memberProfileRepository.findById(MEMBER_ID)).willReturn(Optional.empty());

        assertThatThrownBy(() -> memberService.deleteAccount(MEMBER_ID))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("회원 정보를 찾을 수 없습니다.");

        verify(memberProfileRepository, never()).delete(any());
        verify(memberConsentRepository, never()).deleteAllByMemberId(any());
        verify(historyUsageConsentRepository, never()).deleteById(any());
        verify(appleTokenRevocationService, never()).scheduleForMember(any());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @DisplayName("Apple 철회 작업 생성에 실패하면 회원 탈퇴 처리를 시작하지 않는다")
    @Test
    void deleteAccountStopsWhenAppleRevocationSchedulingFails() {
        MemberProfile member = memberProfile();
        given(memberProfileRepository.findById(MEMBER_ID)).willReturn(Optional.of(member));
        willThrow(new IllegalStateException("철회 작업 저장 실패"))
                .given(appleTokenRevocationService).scheduleForMember(any());

        assertThatThrownBy(() -> memberService.deleteAccount(MEMBER_ID))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("철회 작업 저장 실패");

        assertThat(member.getStatus()).isEqualTo(MemberStatus.ACTIVE);
        verify(memberConsentRepository, never()).deleteAllByMemberId(any());
        verify(historyUsageConsentRepository, never()).deleteById(any());
        verify(refreshTokenService, never()).revokeAllForMember(any(), any());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void googleDeletionReusesWithdrawalAfterLockedIdentityCheck() {
        MemberProfile member = memberProfile();
        given(memberProfileRepository.findBySsoIdentityForUpdate("google", "external-1"))
                .willReturn(Optional.of(member));
        given(clock.instant()).willReturn(WITHDRAWN_AT);

        memberService.deleteGoogleAccount("external-1");

        assertThat(member.getStatus()).isEqualTo(MemberStatus.WITHDRAWN);
        assertThat(member.getSsoExternalId()).isNull();
        verify(memberConsentRepository).deleteAllByMemberId(member.getId());
        verify(refreshTokenService).revokeAllForMember(member.getId(), RefreshTokenRevocationReason.ACCOUNT_DELETED);
        verify(eventPublisher).publishEvent(new MemberDeletedEvent(member.getId()));
    }

    @Test
    void unregisteredGoogleIdentityDoesNotCreateOrDeleteAccount() {
        given(memberProfileRepository.findBySsoIdentityForUpdate("google", "unknown"))
                .willReturn(Optional.empty());

        memberService.deleteGoogleAccount("unknown");

        verify(memberProfileRepository, never()).findByIdForUpdate(any());
        verify(memberProfileRepository, never()).save(any());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void alreadyWithdrawnMemberDoesNotPublishAnotherDeletion() {
        MemberProfile member = memberProfile();
        member.withdraw(WITHDRAWN_AT);
        given(memberProfileRepository.findBySsoIdentityForUpdate("google", "external-1"))
                .willReturn(Optional.of(member));

        memberService.deleteGoogleAccount("external-1");

        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void changedAccountConnectionCannotDeleteAnotherIdentity() {
        for (MemberProfile changed : java.util.List.of(
                MemberProfile.create("apple", "external-1", null, null),
                MemberProfile.create("google", "different-sub", null, null))) {
            given(memberProfileRepository.findBySsoIdentityForUpdate("google", "external-1"))
                    .willReturn(Optional.of(changed));
            memberService.deleteGoogleAccount("external-1");
            assertThat(changed.isActive()).isTrue();
        }
        verify(eventPublisher, never()).publishEvent(any());
    }

    private MemberProfile memberProfile() {
        return MemberProfile.create(
                "google",
                "external-1",
                "F",
                1995
        );
    }
}
