package com.recommendfood.backend.member.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Set;
import java.util.UUID;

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
import com.recommendfood.backend.member.internal.records.SsoAccount;
import com.recommendfood.backend.member.internal.repository.ConsentDocumentRepository;
import com.recommendfood.backend.member.internal.repository.MemberAppleCredentialRepository;
import com.recommendfood.backend.member.internal.repository.MemberConsentRepository;
import com.recommendfood.backend.member.internal.repository.MemberProfileRepository;

@DataJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({
        AuthService.class,
        AuthSessionService.class,
        AppleCredentialService.class,
        AppleRefreshTokenCipher.class,
        ConsentDocumentQueryService.class,
        ConsentDocumentPresentationService.class,
        RequiredConsentService.class,
        AuthRequiredConsentIntegrationTest.ClockConfig.class
})
class AuthRequiredConsentIntegrationTest {
    @Test
    void japaneseSignupWithoutPublishedLegalTextRollsBackMemberAndDoesNotIssueSession() {
        var document = consentDocumentRepository.save(document("ja-unpublished"));
        assertThatThrownBy(() -> authSessionService.signUp("google", account("ja-blocked"),
                new DeviceSessionInfo("device", "ios"), Set.of(document.getId()), com.recommendfood.common.localization.ContentLanguage.JAPANESE))
                .isInstanceOf(com.recommendfood.backend.common.localization.ContentLanguageUnavailableException.class);
        assertThat(memberProfileRepository.count()).isZero();
        assertThat(memberConsentRepository.count()).isZero();
        org.mockito.Mockito.verify(refreshTokenService, org.mockito.Mockito.never()).issue(any(), any());
    }

    @Test
    void japaneseAppleSignupWithoutLegalTextDoesNotStoreCredentialOrSession() {
        var document = consentDocumentRepository.save(document("ja-apple-unpublished"));
        assertThatThrownBy(() -> authSessionService.signUpWithAppleCredential(
                new AppleAuthorizationGrant(account("ja-apple-blocked"), "test-refresh-token"),
                new DeviceSessionInfo("device", "ios"), Set.of(document.getId()), com.recommendfood.common.localization.ContentLanguage.JAPANESE))
                .isInstanceOf(com.recommendfood.backend.common.localization.ContentLanguageUnavailableException.class);
        assertThat(memberProfileRepository.count()).isZero();
        assertThat(appleCredentialRepository.count()).isZero();
        org.mockito.Mockito.verify(refreshTokenService, org.mockito.Mockito.never()).issue(any(), any());
    }

    private static final Instant NOW = Instant.parse("2026-08-06T12:00:00Z");

    @Autowired
    private AuthSessionService authSessionService;

    @Autowired
    private ConsentDocumentRepository consentDocumentRepository;

    @Autowired
    private MemberConsentRepository memberConsentRepository;

    @Autowired
    private MemberProfileRepository memberProfileRepository;

    @Autowired
    private MemberAppleCredentialRepository appleCredentialRepository;

    @MockitoBean
    private RefreshTokenService refreshTokenService;

    @BeforeEach
    void clearConsentFixtures() {
        memberConsentRepository.deleteAll();
        appleCredentialRepository.deleteAll();
        memberProfileRepository.deleteAll();
        consentDocumentRepository.deleteAll();
    }

    @DisplayName("회원과 필수 문서 결정 이력을 하나의 회원가입 트랜잭션으로 저장한다")
    @Test
    void signUpStoresMemberConsentAndSessionAtomically() {
        ConsentDocument requiredDocument = consentDocumentRepository.save(document("terms-atomic"));
        given(refreshTokenService.issue(any(), any())).willReturn(tokens());

        var result = authSessionService.signUp(
                "google",
                account("atomic-success"),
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

    @DisplayName("필수 문서 검증 실패 시 먼저 생성한 회원도 롤백한다")
    @Test
    void signUpRollsBackMemberWhenRequiredConsentValidationFails() {
        consentDocumentRepository.save(document("terms-rollback"));

        assertThatThrownBy(() -> authSessionService.signUp(
                "google",
                account("atomic-failure"),
                new DeviceSessionInfo("device", "android"),
                Set.of()
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("현재 필수 확인 문서가 누락되었거나 유효하지 않습니다.");

        assertThat(memberProfileRepository.findBySsoProviderAndSsoExternalId(
                "google",
                "atomic-failure"
        )).isEmpty();
    }

    @DisplayName("여러 필수 문서를 모두 제출하면 선택 문서 미동의와 관계없이 가입한다")
    @Test
    void signUpStoresAllRequiredConsentsWithoutOptionalConsent() {
        ConsentDocument terms = consentDocumentRepository.save(document(
                ConsentType.SERVICE_TERMS,
                "terms-all",
                true,
                NOW.minusSeconds(60)
        ));
        ConsentDocument privacy = consentDocumentRepository.save(document(
                ConsentType.PRIVACY_PROCESSING,
                "privacy-all",
                true,
                NOW.minusSeconds(60)
        ));
        consentDocumentRepository.save(document(
                ConsentType.PERSONALIZED_ADS,
                "ads-optional",
                false,
                NOW.minusSeconds(60)
        ));
        given(refreshTokenService.issue(any(), any())).willReturn(tokens());

        var result = authSessionService.signUp(
                "google",
                account("all-required"),
                new DeviceSessionInfo("device", "ios"),
                Set.of(terms.getId(), privacy.getId())
        );

        assertThat(memberProfileRepository.findById(result.member().getId())).isPresent();
        assertThat(memberConsentRepository.findAllByMemberIdOrderByDecidedAtAscIdAsc(
                result.member().getId()
        ))
                .hasSize(2)
                .extracting(consent -> consent.getDocument().getId())
                .containsExactlyInAnyOrder(terms.getId(), privacy.getId());
    }

    @DisplayName("알 수 없는 문서 ID가 포함되면 회원과 동의 이력을 롤백한다")
    @Test
    void signUpRollsBackForUnknownRequiredDocumentId() {
        ConsentDocument required = consentDocumentRepository.save(document("terms-unknown"));

        assertThatThrownBy(() -> authSessionService.signUp(
                "google",
                account("unknown-document"),
                new DeviceSessionInfo("device", "android"),
                Set.of(required.getId(), UUID.randomUUID())
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("현재 필수 확인 문서가 누락되었거나 유효하지 않습니다.");

        assertNoMemberOrConsent("unknown-document");
    }

    @DisplayName("화면 조회 후 필수 문서가 개정되면 구버전 ID로의 가입을 롤백한다")
    @Test
    void signUpRollsBackWhenRequiredDocumentChangesBeforeSubmission() {
        ConsentDocument oldDocument = consentDocumentRepository.save(document(
                ConsentType.SERVICE_TERMS,
                "terms-old",
                true,
                NOW.minusSeconds(120)
        ));
        consentDocumentRepository.save(document(
                ConsentType.SERVICE_TERMS,
                "terms-current",
                true,
                NOW.minusSeconds(60)
        ));

        assertThatThrownBy(() -> authSessionService.signUp(
                "google",
                account("stale-document"),
                new DeviceSessionInfo("device", "ios"),
                Set.of(oldDocument.getId())
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("현재 필수 확인 문서가 누락되었거나 유효하지 않습니다.");

        assertNoMemberOrConsent("stale-document");
    }

    @DisplayName("필수 문서 결정 저장 후 토큰 발급이 실패하면 회원과 결정 이력을 모두 롤백한다")
    @Test
    void signUpRollsBackMemberAndConsentWhenTokenIssuanceFails() {
        ConsentDocument required = consentDocumentRepository.save(document("terms-token-failure"));
        willThrow(new IllegalStateException("토큰 발급 실패"))
                .given(refreshTokenService)
                .issue(any(), any());

        assertThatThrownBy(() -> authSessionService.signUp(
                "google",
                account("token-failure"),
                new DeviceSessionInfo("device", "ios"),
                Set.of(required.getId())
        ))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("토큰 발급 실패");

        assertNoMemberOrConsent("token-failure");
    }

    @DisplayName("Apple 자체 토큰 발급 실패 시 회원, 동의와 암호화 credential을 함께 롤백한다")
    @Test
    void appleSignUpRollsBackCredentialWhenTokenIssuanceFails() {
        ConsentDocument required = consentDocumentRepository.save(document("apple-token-failure"));
        willThrow(new IllegalStateException("토큰 발급 실패"))
                .given(refreshTokenService)
                .issue(any(), any());

        assertThatThrownBy(() -> authSessionService.signUpWithAppleCredential(
                new AppleAuthorizationGrant(account("apple-rollback"), "apple-refresh-token"),
                new DeviceSessionInfo("device", "ios"),
                Set.of(required.getId())
        ))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("토큰 발급 실패");

        assertThat(memberProfileRepository.findBySsoProviderAndSsoExternalId(
                "apple",
                "apple-rollback"
        )).isEmpty();
        assertThat(memberConsentRepository.count()).isZero();
        assertThat(appleCredentialRepository.count()).isZero();
    }

    /** 회원과 동의 이력이 함께 롤백됐는지 확인한다. */
    private void assertNoMemberOrConsent(String externalId) {
        assertThat(memberProfileRepository.findBySsoProviderAndSsoExternalId(
                "google",
                externalId
        )).isEmpty();
        assertThat(memberConsentRepository.count()).isZero();
    }

    private ConsentDocument document(String version) {
        return document(
                ConsentType.SERVICE_TERMS,
                version,
                true,
                NOW.minusSeconds(60)
        );
    }

    /** 지정한 유형·필수 여부·시행 시각의 통합 테스트 문서를 생성한다. */
    private ConsentDocument document(
            ConsentType type,
            String version,
            boolean required,
            Instant effectiveAt
    ) {
        return ConsentDocument.create(
                type,
                version,
                version,
                required,
                effectiveAt,
                "https://meochuri.xyz/terms/" + version,
                "a".repeat(64),
                NOW.minusSeconds(120)
        );
    }

    private SsoAccount account(String externalId) {
        return new SsoAccount(externalId);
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

        @Bean
        AppleCredentialEncryptionProperties appleCredentialEncryptionProperties() {
            return new AppleCredentialEncryptionProperties(
                    "v1",
                    "v1=" + Base64.getEncoder().encodeToString(new byte[32])
            );
        }
    }
}
