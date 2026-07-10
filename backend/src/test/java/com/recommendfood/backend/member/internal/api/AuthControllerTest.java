package com.recommendfood.backend.member.internal.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.recommendfood.backend.common.JwtTokenService;
import com.recommendfood.backend.member.internal.application.AuthService;
import com.recommendfood.backend.member.internal.application.MemberService;
import com.recommendfood.backend.member.internal.domain.MemberProfile;
import com.recommendfood.backend.member.internal.records.MemberProfileCommand;
import com.recommendfood.backend.member.internal.records.SsoAccount;

@WebMvcTest(AuthController.class)
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private MemberService memberService;

    @MockitoBean
    private JwtTokenService jwtTokenService;

    @DisplayName("기존 SSO 회원 로그인은 프로필과 액세스 토큰을 반환한다")
    @Test
    void loginReturnsRegisteredProfileWithAccessToken() throws Exception {
        MemberProfile profile = MemberProfile.create(
                "google",
                "external-1",
                "user@example.com",
                "Google User",
                "민지",
                "F",
                1995
        );
        given(authService.findMember("google", "external-1")).willReturn(Optional.of(profile));
        given(jwtTokenService.issueAccessToken(profile.getId())).willReturn("access-token");

        mockMvc.perform(post("/api/auth/sso/google/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "externalId": "external-1",
                                  "email": "user@example.com",
                                  "displayName": "Google User",
                                  "idToken": "id-token"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.registered").value(true))
                .andExpect(jsonPath("$.name").value("민지"))
                .andExpect(jsonPath("$.gender").value("F"))
                .andExpect(jsonPath("$.birthYear").value(1995))
                .andExpect(jsonPath("$.accessToken").value("access-token"));
    }

    @DisplayName("미가입 SSO 계정 로그인은 미등록 상태를 반환한다")
    @Test
    void loginReturnsUnregisteredWhenMemberDoesNotExist() throws Exception {
        given(authService.findMember("google", "external-1")).willReturn(Optional.empty());

        mockMvc.perform(post("/api/auth/sso/google/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "externalId": "external-1",
                                  "email": "user@example.com"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.registered").value(false))
                .andExpect(jsonPath("$.accessToken").doesNotExist());
    }

    @DisplayName("SSO 로그인 externalId가 비어 있으면 400을 반환한다")
    @Test
    void loginRejectsBlankExternalId() throws Exception {
        mockMvc.perform(post("/api/auth/sso/google/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "externalId": "",
                                  "email": "user@example.com"
                                }
                                """))
                .andExpect(status().isBadRequest());
    }

    @DisplayName("SSO 회원가입은 계정 정보와 프로필 command를 서비스에 전달한다")
    @Test
    void signUpPassesSsoAccountAndProfileCommand() throws Exception {
        MemberProfile profile = MemberProfile.create(
                "google",
                "external-1",
                "user@example.com",
                "Google User",
                "민지",
                "F",
                1995
        );
        given(authService.signUp(eq("google"), any(), any())).willReturn(profile);
        given(jwtTokenService.issueAccessToken(profile.getId())).willReturn("access-token");

        mockMvc.perform(post("/api/auth/sso/google/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "externalId": "external-1",
                                  "email": "user@example.com",
                                  "displayName": "Google User",
                                  "idToken": "id-token",
                                  "name": "민지",
                                  "gender": "F",
                                  "birthYear": 1995
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("민지"))
                .andExpect(jsonPath("$.gender").value("F"))
                .andExpect(jsonPath("$.birthYear").value(1995))
                .andExpect(jsonPath("$.accessToken").value("access-token"));

        ArgumentCaptor<SsoAccount> accountCaptor = ArgumentCaptor.forClass(SsoAccount.class);
        ArgumentCaptor<MemberProfileCommand> profileCaptor = ArgumentCaptor.forClass(MemberProfileCommand.class);
        verify(authService).signUp(eq("google"), accountCaptor.capture(), profileCaptor.capture());
        org.assertj.core.api.Assertions.assertThat(accountCaptor.getValue().externalId()).isEqualTo("external-1");
        org.assertj.core.api.Assertions.assertThat(accountCaptor.getValue().email()).isEqualTo("user@example.com");
        org.assertj.core.api.Assertions.assertThat(profileCaptor.getValue().name()).isEqualTo("민지");
        org.assertj.core.api.Assertions.assertThat(profileCaptor.getValue().gender()).isEqualTo("F");
        org.assertj.core.api.Assertions.assertThat(profileCaptor.getValue().birthYear()).isEqualTo(1995);
    }

    @DisplayName("SSO 회원가입 gender가 허용값이 아니면 400을 반환한다")
    @Test
    void signUpRejectsInvalidGender() throws Exception {
        mockMvc.perform(post("/api/auth/sso/google/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "externalId": "external-1",
                                  "email": "user@example.com",
                                  "name": "민지",
                                  "gender": "X"
                                }
                                """))
                .andExpect(status().isBadRequest());
    }

    @DisplayName("SSO 계정 삭제는 provider와 externalId로 처리하고 204를 반환한다")
    @Test
    void deleteAccountReturnsNoContent() throws Exception {
        mockMvc.perform(delete("/api/auth/sso/google/me")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "externalId": "external-1",
                                  "email": "user@example.com"
                                }
                                """))
                .andExpect(status().isNoContent());

        verify(memberService).deleteAccount("google", "external-1");
    }
}
