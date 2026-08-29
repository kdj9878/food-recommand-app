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
 * 회원가입 필수 문서와 기존 회원의 중요 변경 재동의를 검증하고 결정 이력을 기록한다.
 */
@Service
public class RequiredConsentService {

    private final ConsentDocumentQueryService consentDocumentQueryService;
    private final MemberConsentRepository memberConsentRepository;
    private final MemberProfileRepository memberProfileRepository;
    private final Clock clock;

    /**
     * 필수 문서 검증과 결정 이력 저장에 필요한 의존성을 초기화한다.
     *
     * @param consentDocumentQueryService 현재 동의 문서 조회 서비스
     * @param memberConsentRepository 회원 동의 결정 이력 저장소
     * @param memberProfileRepository 활성 회원 조회와 재동의 저장 직렬화 저장소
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

    /**
     * 기존 회원이 중요 변경 후 다시 동의해야 하는 현재 필수 문서를 조회한다.
     *
     * <p>확인 정책 버전이 없는 처리방침 확인 문서와 같은 유형·확인 정책 버전의 동의 이력이
     * 이미 있는 문서는 제외한다.</p>
     *
     * @param memberId 조회할 활성 회원 식별자
     * @return 문서 유형 순서를 유지한 재동의 대상 목록
     * @throws IllegalArgumentException 회원이 없거나 비활성 상태인 경우
     */
    @Transactional(readOnly = true)
    public List<ConsentDocument> getPendingRequiredDocuments(UUID memberId) {
        MemberProfile member = memberProfileRepository.findById(memberId)
                .filter(MemberProfile::isActive)
                .orElseThrow(() -> new IllegalArgumentException("회원 정보를 찾을 수 없습니다."));
        return pendingRequiredDocuments(member.getId());
    }

    /**
     * 기존 회원에게 서비스 진입 전에 동의할 중요 필수 문서가 남아 있는지 확인한다.
     *
     * @param memberId 확인할 활성 회원 식별자
     * @return 재동의 대상이 하나 이상 있으면 {@code true}
     * @throws IllegalArgumentException 회원이 없거나 비활성 상태인 경우
     */
    @Transactional(readOnly = true)
    public boolean hasPendingRequiredDocuments(UUID memberId) {
        return !getPendingRequiredDocuments(memberId).isEmpty();
    }

    /**
     * 현재 재동의 대상 ID가 정확히 제출됐는지 확인하고 새 동의 이력을 기록한다.
     *
     * @param memberId 동의할 활성 회원 식별자
     * @param submittedDocumentIds 화면에서 동의한 재동의 문서 ID 집합
     * @throws NullPointerException 문서 ID 집합이 {@code null}인 경우
     * @throws IllegalArgumentException 회원이 없거나 제출 목록이 현재 대상과 다른 경우
     */
    @Transactional
    public void recordPendingRequiredDecisions(
            UUID memberId,
            Set<UUID> submittedDocumentIds
    ) {
        Objects.requireNonNull(submittedDocumentIds, "재동의 문서 ID는 필수입니다.");
        if (submittedDocumentIds.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("재동의 문서 ID에는 null을 포함할 수 없습니다.");
        }
        MemberProfile member = memberProfileRepository.findByIdForUpdate(memberId)
                .filter(MemberProfile::isActive)
                .orElseThrow(() -> new IllegalArgumentException("회원 정보를 찾을 수 없습니다."));
        List<ConsentDocument> pendingDocuments = pendingRequiredDocuments(member.getId());
        Set<UUID> pendingDocumentIds = pendingDocuments.stream()
                .map(ConsentDocument::getId)
                .collect(Collectors.toUnmodifiableSet());
        if (!pendingDocumentIds.equals(Set.copyOf(submittedDocumentIds))) {
            // 화면 조회 이후 문서 개정이나 중복 요청에 오래된 결정을 기록하지 않도록 차단
            throw new IllegalArgumentException("현재 재동의 문서가 누락되었거나 유효하지 않습니다.");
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

    /** 회원의 현재 중요 변경 재동의 대상 선별. */
    private List<ConsentDocument> pendingRequiredDocuments(UUID memberId) {
        return consentDocumentQueryService.getCurrentDocuments().stream()
                .filter(ConsentDocument::isRequired)
                .filter(document -> document.getExistingMemberConfirmationVersion() != null)
                .filter(document -> !memberConsentRepository
                        .existsAgreedExistingMemberConfirmation(
                                memberId,
                                document.getType(),
                                document.getExistingMemberConfirmationVersion()
                        ))
                .toList();
    }

}
