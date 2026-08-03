package com.recommendfood.backend.member.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import com.recommendfood.backend.member.HistoryUsageConsentStatus;
import com.recommendfood.backend.member.HistoryUsageConsentWithdrawnEvent;
import com.recommendfood.backend.member.internal.domain.MemberHistoryUsageConsent;
import com.recommendfood.backend.member.internal.domain.MemberProfile;
import com.recommendfood.backend.member.internal.records.HistoryUsageConsentCommand;
import com.recommendfood.backend.member.internal.repository.MemberHistoryUsageConsentRepository;
import com.recommendfood.backend.member.internal.repository.MemberProfileRepository;

@ExtendWith(MockitoExtension.class)
class HistoryUsageConsentCommandServiceTest {

    private static final UUID MEMBER_ID =
            UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final Instant NOW = Instant.parse("2026-08-02T00:00:00Z");
    private static final HistoryUsageConsentProperties PROPERTIES =
            new HistoryUsageConsentProperties("privacy-v1");

    @Mock
    private MemberProfileRepository memberProfileRepository;

    @Mock
    private MemberHistoryUsageConsentRepository consentRepository;

    @Mock
    private HistoryUsageConsentQueryService consentQueryService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private HistoryUsageConsentCommandService commandService;

    @BeforeEach
    void setUp() {
        commandService = new HistoryUsageConsentCommandService(
                memberProfileRepository,
                consentRepository,
                consentQueryService,
                PROPERTIES,
                Clock.fixed(NOW, ZoneOffset.UTC),
                eventPublisher
        );
        given(memberProfileRepository.findByIdForUpdate(MEMBER_ID))
                .willReturn(Optional.of(memberProfile()));
    }

    @DisplayName("현재 정책에 동의하면 새 동의 상태를 저장한다")
    @Test
    void updateConsentCreatesConsentForCurrentPolicy() {
        HistoryUsageConsentStatus expected = status(true, "privacy-v1", NOW, null, NOW);
        given(consentRepository.findById(MEMBER_ID)).willReturn(Optional.empty());
        given(consentQueryService.getConsentStatus(MEMBER_ID)).willReturn(expected);

        HistoryUsageConsentStatus result = commandService.updateConsent(
                MEMBER_ID,
                new HistoryUsageConsentCommand(true, "privacy-v1")
        );

        ArgumentCaptor<MemberHistoryUsageConsent> captor =
                ArgumentCaptor.forClass(MemberHistoryUsageConsent.class);
        verify(consentRepository).save(captor.capture());
        assertThat(captor.getValue().getPolicyVersion()).isEqualTo("privacy-v1");
        assertThat(captor.getValue().getAgreedAt()).isEqualTo(NOW);
        assertThat(result).isEqualTo(expected);
    }

    @DisplayName("같은 정책의 중복 동의는 기존 동의 시각을 유지한다")
    @Test
    void updateConsentKeepsExistingAgreementTime() {
        Instant originalAgreedAt = NOW.minusSeconds(60);
        MemberHistoryUsageConsent consent = MemberHistoryUsageConsent.consented(
                MEMBER_ID,
                "privacy-v1",
                originalAgreedAt
        );
        given(consentRepository.findById(MEMBER_ID)).willReturn(Optional.of(consent));
        given(consentQueryService.getConsentStatus(MEMBER_ID)).willReturn(
                status(true, "privacy-v1", originalAgreedAt, null, originalAgreedAt)
        );

        commandService.updateConsent(
                MEMBER_ID,
                new HistoryUsageConsentCommand(true, "privacy-v1")
        );

        assertThat(consent.getAgreedAt()).isEqualTo(originalAgreedAt);
        verify(consentRepository).save(consent);
    }

    @DisplayName("현재 정책과 다른 버전의 동의 요청을 거부한다")
    @Test
    void updateConsentRejectsInvalidPolicyVersion() {
        assertThatThrownBy(() -> commandService.updateConsent(
                MEMBER_ID,
                new HistoryUsageConsentCommand(true, "privacy-v0")
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("유효하지 않은 이력 활용 동의 정책 버전입니다.");

        verify(consentRepository, never()).save(any());
    }

    @DisplayName("저장된 동의가 없는 회원의 철회 요청도 미동의 성공으로 처리한다")
    @Test
    void updateConsentTreatsWithdrawalWithoutRecordAsSuccess() {
        HistoryUsageConsentStatus expected = status(false, null, null, null, null);
        given(consentRepository.findById(MEMBER_ID)).willReturn(Optional.empty());
        given(consentQueryService.getConsentStatus(MEMBER_ID)).willReturn(expected);

        HistoryUsageConsentStatus result = commandService.updateConsent(
                MEMBER_ID,
                new HistoryUsageConsentCommand(false, null)
        );

        assertThat(result).isEqualTo(expected);
        verify(consentRepository, never()).save(any());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @DisplayName("동의 상태를 처음 철회하면 후속 처리 이벤트를 발행한다")
    @Test
    void updateConsentPublishesWithdrawalEvent() {
        Instant agreedAt = NOW.minusSeconds(60);
        MemberHistoryUsageConsent consent =
                MemberHistoryUsageConsent.consented(MEMBER_ID, "privacy-v1", agreedAt);
        given(consentRepository.findById(MEMBER_ID)).willReturn(Optional.of(consent));
        given(consentQueryService.getConsentStatus(MEMBER_ID)).willReturn(
                status(false, "privacy-v1", agreedAt, NOW, NOW)
        );

        commandService.updateConsent(
                MEMBER_ID,
                new HistoryUsageConsentCommand(false, null)
        );

        ArgumentCaptor<HistoryUsageConsentWithdrawnEvent> eventCaptor =
                ArgumentCaptor.forClass(HistoryUsageConsentWithdrawnEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getValue().memberId()).isEqualTo(MEMBER_ID);
        assertThat(eventCaptor.getValue().withdrawnAt()).isEqualTo(NOW);
    }

    @DisplayName("중복 철회는 최초 철회 시각을 유지한다")
    @Test
    void updateConsentKeepsFirstWithdrawalTime() {
        Instant agreedAt = NOW.minusSeconds(120);
        Instant withdrawnAt = NOW.minusSeconds(60);
        MemberHistoryUsageConsent consent =
                MemberHistoryUsageConsent.consented(MEMBER_ID, "privacy-v1", agreedAt);
        consent.withdraw(withdrawnAt);
        given(consentRepository.findById(MEMBER_ID)).willReturn(Optional.of(consent));
        given(consentQueryService.getConsentStatus(MEMBER_ID)).willReturn(
                status(false, "privacy-v1", agreedAt, withdrawnAt, withdrawnAt)
        );

        commandService.updateConsent(
                MEMBER_ID,
                new HistoryUsageConsentCommand(false, null)
        );

        assertThat(consent.getWithdrawnAt()).isEqualTo(withdrawnAt);
        verify(eventPublisher, never()).publishEvent(any());
    }

    @DisplayName("활성 회원이 아니면 동의 상태를 변경할 수 없다")
    @Test
    void updateConsentRejectsUnknownMember() {
        given(memberProfileRepository.findByIdForUpdate(MEMBER_ID)).willReturn(Optional.empty());

        assertThatThrownBy(() -> commandService.updateConsent(
                MEMBER_ID,
                new HistoryUsageConsentCommand(true, "privacy-v1")
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("회원 정보를 찾을 수 없습니다.");
    }

    private HistoryUsageConsentStatus status(
            boolean consented,
            String policyVersion,
            Instant agreedAt,
            Instant withdrawnAt,
            Instant updatedAt
    ) {
        return new HistoryUsageConsentStatus(
                consented,
                policyVersion,
                "privacy-v1",
                agreedAt,
                withdrawnAt,
                updatedAt
        );
    }

    private MemberProfile memberProfile() {
        return MemberProfile.create(
                "google",
                "external-1",
                "user@example.com",
                "Google User",
                "회원",
                null,
                null
        );
    }
}
