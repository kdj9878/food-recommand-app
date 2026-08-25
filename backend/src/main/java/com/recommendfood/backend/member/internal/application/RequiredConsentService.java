package com.recommendfood.backend.member.internal.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.recommendfood.backend.member.internal.domain.ConsentDocument;
import com.recommendfood.backend.member.internal.domain.MemberConsent;
import com.recommendfood.backend.member.internal.domain.MemberConsentDecision;
import com.recommendfood.backend.member.internal.domain.MemberProfile;
import com.recommendfood.backend.member.internal.repository.MemberConsentRepository;

/**
 * 회원가입 시 현재 필수 문서를 검증하고 약관 동의·처리방침 확인 이력을 기록한다.
 */
@Service
public class RequiredConsentService {

    private final ConsentDocumentQueryService consentDocumentQueryService;
    private final MemberConsentRepository memberConsentRepository;
    private final Clock clock;

    /**
     * 필수 문서 검증과 결정 이력 저장에 필요한 의존성을 초기화한다.
     *
     * @param consentDocumentQueryService 현재 동의 문서 조회 서비스
     * @param memberConsentRepository 회원 동의 결정 이력 저장소
     * @param clock 동의 결정 시각을 생성할 서버 시계
     */
    public RequiredConsentService(
            ConsentDocumentQueryService consentDocumentQueryService,
            MemberConsentRepository memberConsentRepository,
            Clock clock
    ) {
        this.consentDocumentQueryService = consentDocumentQueryService;
        this.memberConsentRepository = memberConsentRepository;
        this.clock = clock;
    }

    /**
     * 제출된 문서 ID가 현재 필수 문서와 정확히 일치하는지 확인하고 결정 이력을 저장한다.
     *
     * @param member 필수 문서를 확인한 신규 또는 재가입 회원
     * @param submittedDocumentIds 클라이언트가 확인하거나 동의한 필수 문서 ID 집합
     * @throws NullPointerException 회원 또는 문서 ID 집합이 {@code null}인 경우
     * @throws IllegalArgumentException 필수 문서가 누락되거나 현재 문서가 아닌 ID가 포함된 경우
     * @throws IllegalStateException 현재 시행 중인 필수 문서가 하나도 없는 경우
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordRequiredDecisions(
            MemberProfile member,
            Set<UUID> submittedDocumentIds
    ) {
        Objects.requireNonNull(member, "문서를 확인한 회원은 필수입니다.");
        Objects.requireNonNull(submittedDocumentIds, "필수 문서 ID는 필수입니다.");
        if (submittedDocumentIds.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("필수 문서 ID에는 null을 포함할 수 없습니다.");
        }

        List<ConsentDocument> requiredDocuments = consentDocumentQueryService
                .getCurrentDocuments()
                .stream()
                .filter(ConsentDocument::isRequired)
                .toList();
        if (requiredDocuments.isEmpty()) {
            throw new IllegalStateException("현재 시행 중인 필수 확인 문서가 없습니다.");
        }

        Set<UUID> requiredDocumentIds = requiredDocuments.stream()
                .map(ConsentDocument::getId)
                .collect(Collectors.toUnmodifiableSet());
        if (!requiredDocumentIds.equals(Set.copyOf(submittedDocumentIds))) {
            throw new IllegalArgumentException("현재 필수 확인 문서가 누락되었거나 유효하지 않습니다.");
        }

        Instant decidedAt = Instant.now(clock);
        memberConsentRepository.saveAll(requiredDocuments.stream()
                .map(document -> MemberConsent.record(
                        member,
                        document,
                        MemberConsentDecision.AGREED,
                        decidedAt
                ))
                .toList());
    }

}
