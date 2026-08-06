package com.recommendfood.backend.member.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import com.recommendfood.backend.member.internal.domain.MemberProfile;
import com.recommendfood.backend.member.internal.records.AuthTokenPair;
import com.recommendfood.backend.member.internal.records.DeviceSessionInfo;
import com.recommendfood.backend.member.internal.records.MemberProfileCommand;
import com.recommendfood.backend.member.internal.records.SsoAccount;

@ExtendWith(MockitoExtension.class)
class AuthSessionServiceTest {

    @Mock AuthService authService;
    @Mock RefreshTokenService refreshTokenService;
    @Mock RequiredConsentService requiredConsentService;

    @DisplayName("로그인은 회원 조회와 토큰 발급을 하나의 유스케이스로 처리한다")
    @Test
    void loginFindsMemberAndIssuesTokensInOneUseCase() {
        AuthSessionService service = new AuthSessionService(
                authService,
                refreshTokenService,
                requiredConsentService
        );
        MemberProfile member = member();
        DeviceSessionInfo device = new DeviceSessionInfo("device", "android");
        AuthTokenPair tokens = new AuthTokenPair("access", "refresh", 1800, 2592000);
        given(authService.findMember("google", "external")).willReturn(Optional.of(member));
        given(refreshTokenService.issue(member, device)).willReturn(tokens);

        var result = service.login("google", "external", device);

        assertThat(result).isPresent();
        assertThat(result.orElseThrow().tokens()).isSameAs(tokens);
        verify(refreshTokenService).issue(member, device);
    }

    @DisplayName("회원가입은 회원 생성과 토큰 발급을 하나의 유스케이스로 처리한다")
    @Test
    void signUpCreatesMemberAndIssuesTokensInOneUseCase() {
        AuthSessionService service = new AuthSessionService(
                authService,
                refreshTokenService,
                requiredConsentService
        );
        MemberProfile member = member();
        SsoAccount account = new SsoAccount("external", "user@example.com", "Google User");
        MemberProfileCommand profile = new MemberProfileCommand("회원", null, null);
        DeviceSessionInfo device = new DeviceSessionInfo("device", "ios");
        Set<UUID> requiredConsentDocumentIds = Set.of(
                UUID.fromString("11111111-1111-1111-1111-111111111111")
        );
        AuthTokenPair tokens = new AuthTokenPair("access", "refresh", 1800, 2592000);
        given(authService.signUp("google", account, profile)).willReturn(member);
        given(refreshTokenService.issue(member, device)).willReturn(tokens);

        var result = service.signUp(
                "google",
                account,
                profile,
                device,
                requiredConsentDocumentIds
        );

        assertThat(result.member()).isSameAs(member);
        assertThat(result.tokens()).isSameAs(tokens);
        verify(requiredConsentService).recordRequiredAgreements(
                member,
                requiredConsentDocumentIds
        );
        verify(refreshTokenService).issue(member, device);
    }

    private MemberProfile member() {
        return MemberProfile.create("google", "external", "user@example.com", "Google User", "회원", null, null);
    }
}
