package com.recommendfood.backend.member.internal.application;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.context.ApplicationEventPublisher;

import com.recommendfood.backend.member.HistoryUsageConsentStatus;
import com.recommendfood.backend.member.HistoryUsageConsentWithdrawnEvent;
import com.recommendfood.backend.member.internal.domain.MemberHistoryUsageConsent;
import com.recommendfood.backend.member.internal.domain.MemberProfile;
import com.recommendfood.backend.member.internal.records.HistoryUsageConsentCommand;
import com.recommendfood.backend.member.internal.repository.MemberHistoryUsageConsentRepository;
import com.recommendfood.backend.member.internal.repository.MemberProfileRepository;

/**
 * 회원의 이력 활용 동의와 철회를 처리하는 서비스
 */
@Service
public class HistoryUsageConsentCommandService {

    /** 회원 저장소 */
    private final MemberProfileRepository memberProfileRepository;

    /** 이력 활용 동의 저장소 */
    private final MemberHistoryUsageConsentRepository consentRepository;

    /** 이력 활용 동의 조회 서비스 */
    private final HistoryUsageConsentQueryService consentQueryService;

    /** 현재 이력 활용 동의 정책 설정 */
    private final HistoryUsageConsentProperties consentProperties;

    /** 동의·철회 시각을 제공하는 UTC 시계 */
    private final Clock clock;

    /** 동의 철회 후속 처리를 요청하는 이벤트 발행기 */
    private final ApplicationEventPublisher eventPublisher;

    /**
     * 동의 변경에 필요한 의존성을 초기화한다.
     *
     * @param memberProfileRepository 회원 저장소
     * @param consentRepository 이력 활용 동의 저장소
     * @param consentQueryService 이력 활용 동의 조회 서비스
     * @param consentProperties 현재 이력 활용 동의 정책 설정
     * @param clock 동의·철회 시각을 제공하는 시계
     * @param eventPublisher 동의 철회 이벤트 발행기
     */
    public HistoryUsageConsentCommandService(
            MemberProfileRepository memberProfileRepository,
            MemberHistoryUsageConsentRepository consentRepository,
            HistoryUsageConsentQueryService consentQueryService,
            HistoryUsageConsentProperties consentProperties,
            Clock clock,
            ApplicationEventPublisher eventPublisher
    ) {
        this.memberProfileRepository = memberProfileRepository;
        this.consentRepository = consentRepository;
        this.consentQueryService = consentQueryService;
        this.consentProperties = consentProperties;
        this.clock = clock;
        this.eventPublisher = eventPublisher;
    }

    /**
     * 요청한 동의 여부를 현재 회원 상태에 멱등하게 반영한다.
     *
     * @param memberId 변경할 회원 ID
     * @param command 변경할 동의 상태와 정책 버전
     * @return 변경 후 현재 동의 상태
     */
    @Transactional
    public HistoryUsageConsentStatus updateConsent(
            UUID memberId,
            HistoryUsageConsentCommand command
    ) {
        validateActiveMember(memberId);
        if (command == null) {
            throw new IllegalArgumentException("동의 변경 요청은 필수입니다.");
        }
        Instant now = clock.instant();
        if (command.consented()) {
            validateCurrentPolicyVersion(command.policyVersion());
            MemberHistoryUsageConsent consent = consentRepository.findById(memberId)
                    .orElseGet(() -> MemberHistoryUsageConsent.consented(
                            memberId,
                            consentProperties.policyVersion(),
                            now
                    ));
            consent.consent(consentProperties.policyVersion(), now);
            consentRepository.save(consent);
        } else {
            consentRepository.findById(memberId).ifPresent(consent -> {
                boolean wasConsented = consent.isConsented();
                consent.withdraw(now);
                if (wasConsented) {
                    eventPublisher.publishEvent(new HistoryUsageConsentWithdrawnEvent(
                            memberId,
                            now
                    ));
                }
            });
        }
        return consentQueryService.getConsentStatus(memberId);
    }

    /**
     * 요청 정책 버전이 서버의 현재 정책과 일치하는지 검증한다.
     *
     * @param requestedPolicyVersion 클라이언트가 동의한 정책 버전
     */
    private void validateCurrentPolicyVersion(String requestedPolicyVersion) {
        if (!consentProperties.policyVersion().equals(requestedPolicyVersion)) {
            throw new IllegalArgumentException("유효하지 않은 이력 활용 동의 정책 버전입니다.");
        }
    }

    /**
     * 동의 상태를 변경할 활성 회원인지 검증한다.
     *
     * @param memberId 변경을 요청한 회원 ID
     */
    private void validateActiveMember(UUID memberId) {
        memberProfileRepository.findByIdForUpdate(memberId)
                .filter(MemberProfile::isActive)
                .orElseThrow(() -> new IllegalArgumentException("회원 정보를 찾을 수 없습니다."));
    }
}
