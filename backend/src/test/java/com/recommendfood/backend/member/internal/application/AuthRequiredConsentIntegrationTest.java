package com.recommendfood.backend.member.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.recommendfood.backend.member.internal.domain.ConsentDocument;
import com.recommendfood.backend.member.internal.domain.ConsentType;
import com.recommendfood.backend.member.internal.records.AuthTokenPair;
import com.recommendfood.backend.member.internal.records.DeviceSessionInfo;
import com.recommendfood.backend.member.internal.records.MemberProfileCommand;
import com.recommendfood.backend.member.internal.records.SsoAccount;
import com.recommendfood.backend.member.internal.repository.ConsentDocumentRepository;
import com.recommendfood.backend.member.internal.repository.MemberConsentRepository;
import com.recommendfood.backend.member.internal.repository.MemberProfileRepository;

@DataJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({
        AuthService.class,
        AuthSessionService.class,
        ConsentDocumentQueryService.class,
        RequiredConsentService.class,
        AuthRequiredConsentIntegrationTest.ClockConfig.class
})
class AuthRequiredConsentIntegrationTest {

    private static final Instant NOW = Instant.parse("2026-08-06T12:00:00Z");

    @Autowired
    private AuthSessionService authSessionService;

    @Autowired
    private ConsentDocumentRepository consentDocumentRepository;

    @Autowired
    private MemberConsentRepository memberConsentRepository;

    @Autowired
    private MemberProfileRepository memberProfileRepository;

    @MockitoBean
    private RefreshTokenService refreshTokenService;

    @BeforeEach
    void clearConsentFixtures() {
        memberConsentRepository.deleteAll();
        memberProfileRepository.deleteAll();
        consentDocumentRepository.deleteAll();
    }

    @DisplayName("회원과 필수 동의 이력을 하나의 회원가입 트랜잭션으로 저장한다")
    @Test
    void signUpStoresMemberConsentAndSessionAtomically() {
        ConsentDocument requiredDocument = consentDocumentRepository.save(document("terms-atomic"));
        given(refreshTokenService.issue(any(), any())).willReturn(tokens());

        var result = authSessionService.signUp(
                "google",
                account("atomic-success"),
                new MemberProfileCommand("회원", null, null),
                new DeviceSessionInfo("device", "ios"),
                Set.of(requiredDocument.getId())
        );

        assertThat(memberProfileRepository.findById(result.member().getId())).isPresent();
        assertThat(memberConsentRepository.findAllByMemberIdOrderByDecidedAtAscIdAsc(
                result.member().getId()
        )).singleElement()
                .satisfies(consent -> assertThat(consent.getDocument().getId())
                        .isEqualTo(requiredDocument.getId()));
    }

    @DisplayName("필수 동의 검증 실패 시 먼저 생성한 회원도 롤백한다")
    @Test
    void signUpRollsBackMemberWhenRequiredConsentValidationFails() {
        consentDocumentRepository.save(document("terms-rollback"));

        assertThatThrownBy(() -> authSessionService.signUp(
                "google",
                account("atomic-failure"),
                new MemberProfileCommand("회원", null, null),
                new DeviceSessionInfo("device", "android"),
                Set.of()
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("현재 필수 개인정보 동의 문서가 누락되었거나 유효하지 않습니다.");

        assertThat(memberProfileRepository.findBySsoProviderAndSsoExternalId(
                "google",
                "atomic-failure"
        )).isEmpty();
    }

    private ConsentDocument document(String version) {
        return ConsentDocument.create(
                ConsentType.SERVICE_TERMS,
                version,
                "서비스 이용약관",
                true,
                NOW.minusSeconds(60),
                "https://meochuri.xyz/terms/" + version,
                "a".repeat(64),
                NOW.minusSeconds(120)
        );
    }

    private SsoAccount account(String externalId) {
        return new SsoAccount(
                externalId,
                externalId + "@example.com",
                "Consent User"
        );
    }

    private AuthTokenPair tokens() {
        return new AuthTokenPair("access", "refresh", 1800, 2592000);
    }

    @TestConfiguration
    static class ClockConfig {

        @Bean
        Clock clock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }
}
