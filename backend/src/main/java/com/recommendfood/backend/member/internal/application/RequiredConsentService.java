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
import com.recommendfood.backend.member.internal.repository.MemberProfileRepository;

/**
 * 회원가입 시 현재 필수 개인정보 동의 문서를 검증하고 동의 이력을 기록한다.
 */
@Service
public class RequiredConsentService {

    private final ConsentDocumentQueryService consentDocumentQueryService;
    private final MemberConsentRepository memberConsentRepository;
    private final MemberProfileRepository memberProfileRepository;
    private final Clock clock;

    /**
     * 필수 동의 검증과 이력 저장에 필요한 의존성을 초기화한다.
     *
     * @param consentDocumentQueryService 현재 동의 문서 조회 서비스
     * @param memberConsentRepository 회원 동의 결정 이력 저장소
     * @param memberProfileRepository 회원 조회와 필수 동의 직렬화 저장소
     * @param clock 동의 결정 시각을 생성할 서버 시계
     */
    public RequiredConsentService(
            ConsentDocumentQueryService consentDocumentQueryService,
            MemberConsentRepository memberConsentRepository,
            MemberProfileRepository memberProfileRepository,
            Clock clock
    ) {
        this.consentDocumentQueryService = consentDocumentQueryService;
        this.memberConsentRepository = memberConsentRepository;
        this.memberProfileRepository = memberProfileRepository;
        this.clock = clock;
    }

    /**
     * 제출된 문서 ID가 현재 필수 문서와 정확히 일치하는지 확인하고 동의 이력을 저장한다.
     *
     * @param member 동의한 신규 또는 재가입 회원
     * @param submittedDocumentIds 클라이언트가 동의한 필수 문서 ID 집합
     * @throws NullPointerException 회원 또는 문서 ID 집합이 {@code null}인 경우
     * @throws IllegalArgumentException 필수 문서가 누락되거나 현재 문서가 아닌 ID가 포함된 경우
     * @throws IllegalStateException 현재 시행 중인 필수 문서가 하나도 없는 경우
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordRequiredAgreements(
            MemberProfile member,
            Set<UUID> submittedDocumentIds
    ) {
        Objects.requireNonNull(member, "동의 회원은 필수입니다.");
        Objects.requireNonNull(submittedDocumentIds, "필수 동의 문서 ID는 필수입니다.");
        if (submittedDocumentIds.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("필수 동의 문서 ID에는 null을 포함할 수 없습니다.");
        }

        List<ConsentDocument> requiredDocuments = consentDocumentQueryService
                .getCurrentDocuments()
                .stream()
                .filter(ConsentDocument::isRequired)
                .toList();
        if (requiredDocuments.isEmpty()) {
            throw new IllegalStateException("현재 시행 중인 필수 개인정보 동의 문서가 없습니다.");
        }

        Set<UUID> requiredDocumentIds = requiredDocuments.stream()
                .map(ConsentDocument::getId)
                .collect(Collectors.toUnmodifiableSet());
        if (!requiredDocumentIds.equals(Set.copyOf(submittedDocumentIds))) {
            throw new IllegalArgumentException("현재 필수 개인정보 동의 문서가 누락되었거나 유효하지 않습니다.");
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

    /**
     * 로그인 회원의 동의가 필요한 현재 필수 문서 조회
     *
     * @param memberId 활성 회원 식별자
     * @return 정확한 현재 버전에 동의하지 않은 필수 문서 목록
     */
    @Transactional(readOnly = true)
    public List<ConsentDocument> getPendingRequiredDocuments(UUID memberId) {
        MemberProfile member = memberProfileRepository.findById(memberId)
                .filter(MemberProfile::isActive)
                .orElseThrow(() -> new IllegalArgumentException("회원 정보를 찾을 수 없습니다."));
        return pendingRequiredDocuments(member.getId());
    }

    /**
     * 로그인 회원의 현재 필수 문서 동의 기록
     *
     * @param memberId 동의할 활성 회원 식별자
     * @param submittedDocumentIds 화면에서 동의한 미동의 필수 문서 ID 집합
     * @throws IllegalArgumentException 제출 목록이 현재 동의 대상과 다르거나 회원이 비활성인 경우
     * @throws IllegalStateException 현재 시행 중인 필수 문서가 없는 경우
     */
    @Transactional
    public void recordPendingRequiredAgreements(
            UUID memberId,
            Set<UUID> submittedDocumentIds
    ) {
        Objects.requireNonNull(submittedDocumentIds, "필수 동의 문서 ID는 필수입니다.");
        if (submittedDocumentIds.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("필수 동의 문서 ID에는 null을 포함할 수 없습니다.");
        }
        MemberProfile member = memberProfileRepository.findByIdForUpdate(memberId)
                .filter(MemberProfile::isActive)
                .orElseThrow(() -> new IllegalArgumentException("회원 정보를 찾을 수 없습니다."));
        List<ConsentDocument> requiredDocuments = currentRequiredDocuments();
        List<ConsentDocument> pendingDocuments = requiredDocuments.stream()
                .filter(document -> !hasAgreed(memberId, document))
                .toList();
        Set<UUID> pendingDocumentIds = pendingDocuments.stream()
                .map(ConsentDocument::getId)
                .collect(Collectors.toUnmodifiableSet());
        if (!pendingDocumentIds.equals(Set.copyOf(submittedDocumentIds))) {
            // 조회 이후 문서 개정 또는 일부 누락 시 오래된 화면의 동의 저장 방지
            throw new IllegalArgumentException("현재 필수 개인정보 동의 문서가 누락되었거나 유효하지 않습니다.");
        }
        Instant decidedAt = Instant.now(clock);
        memberConsentRepository.saveAll(pendingDocuments.stream()
                .map(document -> MemberConsent.record(
                        member,
                        document,
                        MemberConsentDecision.AGREED,
                        decidedAt
                ))
                .toList());
    }

    private List<ConsentDocument> pendingRequiredDocuments(UUID memberId) {
        return currentRequiredDocuments().stream()
                .filter(document -> !hasAgreed(memberId, document))
                .toList();
    }

    private List<ConsentDocument> currentRequiredDocuments() {
        List<ConsentDocument> requiredDocuments = consentDocumentQueryService
                .getCurrentDocuments()
                .stream()
                .filter(ConsentDocument::isRequired)
                .toList();
        if (requiredDocuments.isEmpty()) {
            throw new IllegalStateException("현재 시행 중인 필수 개인정보 동의 문서가 없습니다.");
        }
        return requiredDocuments;
    }

    private boolean hasAgreed(UUID memberId, ConsentDocument document) {
        return memberConsentRepository.existsByMemberIdAndDocumentIdAndDecision(
                memberId,
                document.getId(),
                MemberConsentDecision.AGREED
        );
    }
}
