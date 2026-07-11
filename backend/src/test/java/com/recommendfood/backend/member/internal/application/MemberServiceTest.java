package com.recommendfood.backend.member.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.util.Optional;
import java.util.Set;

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
import com.recommendfood.backend.member.internal.repository.MemberProfileRepository;

@ExtendWith(MockitoExtension.class)
class MemberServiceTest {

    @Mock
    private MemberProfileRepository memberProfileRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private RefreshTokenService refreshTokenService;

    @InjectMocks
    private MemberService memberService;

    @DisplayName("프로필 수정은 SSO 계정 회원을 찾아 프로필 정보를 갱신한다")
    @Test
    void updateProfileUpdatesExistingMember() {
        MemberProfile member = memberProfile();
        given(memberProfileRepository.findBySsoProviderAndSsoExternalId("google", "external-1"))
                .willReturn(Optional.of(member));

        MemberProfile result = memberService.updateProfile(
                "google",
                "external-1",
                new MemberProfileCommand("준", "M", 1990)
        );

        assertThat(result).isSameAs(member);
        assertThat(member.getName()).isEqualTo("준");
        assertThat(member.getGender()).isEqualTo("M");
        assertThat(member.getBirthYear()).isEqualTo(1990);
    }

    @DisplayName("프로필 수정 대상 회원이 없으면 예외를 던진다")
    @Test
    void updateProfileThrowsExceptionWhenMemberDoesNotExist() {
        given(memberProfileRepository.findBySsoProviderAndSsoExternalId("google", "missing"))
                .willReturn(Optional.empty());

        assertThatThrownBy(() -> memberService.updateProfile(
                "google",
                "missing",
                new MemberProfileCommand("준", "M", 1990)
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("회원 정보를 찾을 수 없습니다.");
    }

    @DisplayName("추천 선호도 조회는 저장된 요리 유형과 카테고리 코드를 반환한다")
    @Test
    void getRecommendationPreferencesReturnsStoredCodes() {
        MemberProfile member = memberProfile();
        member.updateRecommendationPreferences(Set.of("KR", "JP"), Set.of("SOUP"));
        given(memberProfileRepository.findBySsoProviderAndSsoExternalId("google", "external-1"))
                .willReturn(Optional.of(member));

        MemberRecommendationPreferencesCommand result =
                memberService.getRecommendationPreferences("google", "external-1");

        assertThat(result.cuisineTypeCodes()).containsExactlyInAnyOrder("KR", "JP");
        assertThat(result.categoryCodes()).containsExactly("SOUP");
    }

    @DisplayName("추천 선호도 수정에서 null 코드는 빈 집합으로 처리한다")
    @Test
    void updateRecommendationPreferencesTreatsNullCodesAsEmptySets() {
        MemberProfile member = memberProfile();
        member.updateRecommendationPreferences(Set.of("KR"), Set.of("SOUP"));
        given(memberProfileRepository.findBySsoProviderAndSsoExternalId("google", "external-1"))
                .willReturn(Optional.of(member));

        MemberRecommendationPreferencesCommand result = memberService.updateRecommendationPreferences(
                "google",
                "external-1",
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
        given(memberProfileRepository.findBySsoProviderAndSsoExternalId("google", "external-1"))
                .willReturn(Optional.of(member));

        memberService.deleteAccount("google", "external-1");

        assertThat(member.getStatus()).isEqualTo(MemberStatus.WITHDRAWN);
        verify(memberProfileRepository, never()).delete(any());
        verify(refreshTokenService).revokeAllForMember(member.getId(), RefreshTokenRevocationReason.ACCOUNT_DELETED);
        ArgumentCaptor<MemberDeletedEvent> eventCaptor = ArgumentCaptor.forClass(MemberDeletedEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getValue().memberId()).isEqualTo(member.getId());
    }

    @DisplayName("계정 삭제 대상 회원이 없으면 아무 작업도 수행하지 않는다")
    @Test
    void deleteAccountDoesNothingWhenMemberDoesNotExist() {
        given(memberProfileRepository.findBySsoProviderAndSsoExternalId("google", "missing"))
                .willReturn(Optional.empty());

        memberService.deleteAccount("google", "missing");

        verify(memberProfileRepository, never()).delete(any());
        verify(eventPublisher, never()).publishEvent(any());
    }

    private MemberProfile memberProfile() {
        return MemberProfile.create(
                "google",
                "external-1",
                "user@example.com",
                "Google User",
                "민지",
                "F",
                1995
        );
    }
}
