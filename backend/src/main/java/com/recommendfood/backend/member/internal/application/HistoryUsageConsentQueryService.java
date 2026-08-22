package com.recommendfood.backend.member.internal.application;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.recommendfood.backend.member.HistoryUsageConsentReader;
import com.recommendfood.backend.member.HistoryUsageConsentStatus;
import com.recommendfood.backend.member.internal.domain.MemberHistoryUsageConsent;
import com.recommendfood.backend.member.internal.repository.MemberHistoryUsageConsentRepository;

/**
 * 저장된 회원별 이력 활용 동의 상태를 조회하는 서비스
 */
@Service
@Transactional(readOnly = true)
public class HistoryUsageConsentQueryService implements HistoryUsageConsentReader {

    /**
     * 회원별 이력 활용 동의 저장소
     */
    private final MemberHistoryUsageConsentRepository consentRepository;

    /**
     * 현재 이력 활용 동의 정책 설정
     */
    private final HistoryUsageConsentProperties consentProperties;

    /**
     * 동의 상태 조회에 필요한 의존성을 초기화한다.
     *
     * @param consentRepository 회원별 이력 활용 동의 저장소
     * @param consentProperties 현재 이력 활용 동의 정책 설정
     */
    public HistoryUsageConsentQueryService(
            MemberHistoryUsageConsentRepository consentRepository,
            HistoryUsageConsentProperties consentProperties
    ) {
        this.consentRepository = consentRepository;
        this.consentProperties = consentProperties;
    }

    @Override
    public HistoryUsageConsentStatus getConsentStatus(UUID memberId) {
        if (memberId == null) {
            throw new IllegalArgumentException("회원 ID는 필수입니다.");
        }
        return consentRepository.findById(memberId)
                .map(this::toStatus)
                .orElseGet(() -> HistoryUsageConsentStatus.notConsented(
                        consentProperties.policyVersion()
                ));
    }

    /**
     * 내부 동의 엔티티를 모듈 공개 상태로 변환한다.
     *
     * @param consent 변환할 동의 엔티티
     * @return 모듈 외부에 제공할 동의 상태
     */
    private HistoryUsageConsentStatus toStatus(MemberHistoryUsageConsent consent) {
        return new HistoryUsageConsentStatus(
                consent.isConsented()
                        && consentProperties.policyVersion().equals(consent.getPolicyVersion()),
                consent.getPolicyVersion(),
                consentProperties.policyVersion(),
                consent.getAgreedAt(),
                consent.getWithdrawnAt(),
                consent.getUpdatedAt()
        );
    }
}
