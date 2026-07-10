package com.recommendfood.backend.member.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.recommendfood.backend.member.internal.domain.MemberProfile;
import com.recommendfood.backend.member.internal.records.MemberProfileCommand;
import com.recommendfood.backend.member.internal.records.SsoAccount;
import com.recommendfood.backend.member.internal.repository.MemberProfileRepository;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private MemberProfileRepository memberProfileRepository;

    @InjectMocks
    private AuthService authService;

    @DisplayName("SSO 제공자와 외부 ID로 회원을 조회한다")
    @Test
    void findMemberDelegatesToRepository() {
        MemberProfile profile = memberProfile("기존", "M", 1990);
        given(memberProfileRepository.findBySsoProviderAndSsoExternalId("google", "external-1"))
                .willReturn(Optional.of(profile));

        Optional<MemberProfile> result = authService.findMember("google", "external-1");

        assertThat(result).contains(profile);
    }

    @DisplayName("기존 SSO 계정 회원가입은 프로필만 갱신하고 새로 저장하지 않는다")
    @Test
    void signUpUpdatesExistingMemberProfile() {
        MemberProfile profile = memberProfile("기존", "M", 1990);
        given(memberProfileRepository.findBySsoProviderAndSsoExternalId("google", "external-1"))
                .willReturn(Optional.of(profile));

        MemberProfile result = authService.signUp(
                "google",
                new SsoAccount("external-1", "user@example.com", "Google User"),
                new MemberProfileCommand("민지", "F", 1995)
        );

        assertThat(result).isSameAs(profile);
        assertThat(result.getName()).isEqualTo("민지");
        assertThat(result.getGender()).isEqualTo("F");
        assertThat(result.getBirthYear()).isEqualTo(1995);
        verify(memberProfileRepository, never()).save(any());
    }

    @DisplayName("신규 SSO 계정 회원가입은 새 회원 프로필을 생성해 저장한다")
    @Test
    void signUpCreatesNewMemberProfile() {
        given(memberProfileRepository.findBySsoProviderAndSsoExternalId("google", "external-1"))
                .willReturn(Optional.empty());
        given(memberProfileRepository.save(any(MemberProfile.class)))
                .willAnswer(invocation -> invocation.getArgument(0));

        MemberProfile result = authService.signUp(
                "google",
                new SsoAccount("external-1", "user@example.com", "Google User"),
                new MemberProfileCommand("민지", "F", 1995)
        );

        ArgumentCaptor<MemberProfile> profileCaptor = ArgumentCaptor.forClass(MemberProfile.class);
        verify(memberProfileRepository).save(profileCaptor.capture());
        assertThat(result).isSameAs(profileCaptor.getValue());
        assertThat(result.getSsoProvider()).isEqualTo("google");
        assertThat(result.getSsoExternalId()).isEqualTo("external-1");
        assertThat(result.getEmail()).isEqualTo("user@example.com");
        assertThat(result.getSsoDisplayName()).isEqualTo("Google User");
        assertThat(result.getName()).isEqualTo("민지");
    }

    private MemberProfile memberProfile(String name, String gender, Integer birthYear) {
        return MemberProfile.create(
                "google",
                "external-1",
                "user@example.com",
                "Google User",
                name,
                gender,
                birthYear
        );
    }
}
