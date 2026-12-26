package com.recommendfood.backend.member.internal.application;

import java.time.Clock;
import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.recommendfood.backend.member.HistoryUsageConsentStatus;
import com.recommendfood.backend.member.internal.domain.ConsentDocument;
import com.recommendfood.backend.member.internal.domain.ConsentType;
import com.recommendfood.backend.member.internal.domain.MemberConsent;
import com.recommendfood.backend.member.internal.domain.MemberConsentDecision;
import com.recommendfood.backend.member.internal.domain.MemberProfile;
import com.recommendfood.backend.member.internal.records.HistoryUsageConsentCommand;
import com.recommendfood.backend.member.internal.records.OptionalConsentStatus;
import com.recommendfood.backend.member.internal.repository.MemberConsentRepository;
import com.recommendfood.backend.member.internal.repository.MemberProfileRepository;
import com.recommendfood.common.localization.ContentLanguage;

/**
 * 현재 개인정보 선택 동의 상태 조회와 append-only 결정 이력 기록
 *
 * <p>검색·행동 이력 활용은 기존 전용 동의 서비스를 함께 갱신해 추천 분기와 철회 후
 * 데이터 삭제 정책의 동일 적용</p>
 */
@Service
public class OptionalConsentService {

    private final ConsentDocumentQueryService documentQueryService;
    private final MemberConsentRepository consentRepository;
    private final MemberProfileRepository memberRepository;
    private final HistoryUsageConsentQueryService historyUsageQueryService;
    private final HistoryUsageConsentCommandService historyUsageCommandService;
    private final Clock clock;
    private final ConsentDocumentPresentationService presentations;

    /**
     * 선택 동의 처리에 필요한 저장소와 서비스 초기화
     *
     * @param documentQueryService 현재 동의 문서 조회 서비스
     * @param consentRepository 회원 동의 결정 이력 저장소
     * @param memberRepository 회원 저장소
     * @param historyUsageQueryService 이력 활용 동의 조회 서비스
     * @param historyUsageCommandService 이력 활용 동의 변경 서비스
     * @param clock 결정 시각을 제공하는 서버 시계
     * @param presentations 제시 언어의 불변 전문 조회
     */
    public OptionalConsentService(
            ConsentDocumentQueryService documentQueryService,
            MemberConsentRepository consentRepository,
            MemberProfileRepository memberRepository,
            HistoryUsageConsentQueryService historyUsageQueryService,
            HistoryUsageConsentCommandService historyUsageCommandService,
            Clock clock,
            ConsentDocumentPresentationService presentations
    ) {
        this.documentQueryService = documentQueryService;
        this.consentRepository = consentRepository;
        this.memberRepository = memberRepository;
        this.historyUsageQueryService = historyUsageQueryService;
        this.historyUsageCommandService = historyUsageCommandService;
        this.clock = clock;
        this.presentations = presentations;
    }

    /**
     * 현재 시행 중인 선택 문서와 회원 결정을 문서 유형 순서로 반환
     *
     * @param memberId 조회할 활성 회원 ID
     * @return 현재 선택 동의 상태 목록
     */
    @Transactional(readOnly = true)
    public List<OptionalConsentStatus> getCurrentStatuses(UUID memberId) {
        validateActiveMember(memberId, false);
        List<ConsentDocument> documents = currentOptionalDocuments();
        Map<ConsentType, MemberConsent> latestDecisions = latestDecisions(
                memberId,
                documents
        );
        // 이력 활용 문서가 없는 경우 별도 동의 테이블 조회 생략
        HistoryUsageConsentStatus historyUsageStatus = documents.stream()
                .anyMatch(document -> document.getType() == ConsentType.HISTORY_USAGE)
                ? historyUsageQueryService.getConsentStatus(memberId)
                : null;
        return documents.stream()
                .map(document -> toStatus(
                        document,
                        latestDecisions.get(document.getType()),
                        historyUsageStatus
                ))
                .toList();
    }

    /**
     * 현재 선택 문서에 대한 회원 결정의 멱등 기록
     *
     * @param memberId 결정을 내린 활성 회원 ID
     * @param documentId 화면에 제시된 현재 선택 문서 ID
     * @param agreed 동의하면 {@code true}, 거부 또는 철회하면 {@code false}
     * @return 변경 후 해당 선택 동의 상태
     */
    @Transactional
    public OptionalConsentStatus update(
            UUID memberId,
            UUID documentId,
            boolean agreed
    ) {
        return update(memberId, documentId, agreed, ContentLanguage.KOREAN);
    }

    /**
     * 전문 존재를 먼저 확인하고 같은 정책의 동의·거부를 제시 언어와 함께 기록한다.
     * @param memberId 활성 회원 ID
     * @param documentId 현재 선택 정책 ID
     * @param agreed 동의 여부
     * @param language 제시한 문서 언어
     * @return 선택 언어의 문서와 변경 후 동의 상태
     * @throws com.recommendfood.backend.common.localization.ContentLanguageUnavailableException 일본어 전문이 없는 경우
     * @throws IllegalArgumentException 회원 또는 현재 정책 ID가 유효하지 않은 경우
     */
    @Transactional
    public OptionalConsentStatus update(UUID memberId, UUID documentId, boolean agreed, ContentLanguage language) {
        MemberProfile member = validateActiveMember(memberId, true);
        ConsentDocument document = currentOptionalDocuments().stream()
                .filter(candidate -> candidate.getId().equals(documentId))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "현재 변경 가능한 개인정보 선택 동의 문서가 아닙니다."
                ));
        var translation = language == ContentLanguage.JAPANESE ? presentations.require(document, language) : null;
        MemberConsentDecision decision = agreed
                ? MemberConsentDecision.AGREED
                : MemberConsentDecision.DECLINED;

        HistoryUsageConsentStatus historyUsageStatus = null;
        if (document.getType() == ConsentType.HISTORY_USAGE) {
            // 추천 분기와 철회 후 데이터 삭제 적용을 위한 전용 동의 모델 우선 변경
            historyUsageStatus = historyUsageCommandService.updateConsent(
                    memberId,
                    new HistoryUsageConsentCommand(agreed, agreed ? document.getVersion() : null)
            );
        }
        if (document.getType() == ConsentType.GOOGLE_PROFILE && !agreed) {
            // 선택 동의 철회와 프로필 파기의 원자적 처리
            member.clearGoogleProfileData();
        }

        MemberConsent latest = latestDecision(memberId, document.getType()).orElse(null);
        Instant decidedAt;
        if (hasSameDecision(latest, document, decision)) {
            // 동일 요청 재전송 시 감사 이력 중복 생성 방지와 최초 결정 시각 유지
            decidedAt = latest.getDecidedAt();
        } else {
            // 문서 버전 또는 결정 변경 시에만 새 append-only 이력 추가
            decidedAt = nextDecisionTime(latest);
            consentRepository.save(MemberConsent.record(
                    member,
                    document,
                    decision,
                    decidedAt,
                    translation
            ));
        }
        var result = toStatus(document, decision, decidedAt, historyUsageStatus);
        return translation == null ? result : new OptionalConsentStatus(result.documentId(), result.type(), result.version(),
                translation.getTitle(), translation.getContentUrl(), result.effectiveAt(), result.agreed(), result.decidedAt());
    }

    /**
     * 기존 이력 활용 전용 API의 일본어 결정을 불변 전문과 통합 감사 이력에 연결한다.
     * @param memberId 활성 회원 ID
     * @param command 동의 여부와 현재 정책 버전
     * @return 변경 후 이력 활용 선택 동의 상태
     * @throws IllegalArgumentException 현재 이력 활용 정책이 없거나 버전이 다른 경우
     * @throws com.recommendfood.backend.common.localization.ContentLanguageUnavailableException 일본어 전문이 없는 경우
     */
    @Transactional
    public OptionalConsentStatus updateJapaneseHistoryUsage(UUID memberId, HistoryUsageConsentCommand command) {
        var document = currentOptionalDocuments().stream()
                .filter(candidate -> candidate.getType() == ConsentType.HISTORY_USAGE).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("현재 이력 활용 동의 문서가 없습니다."));
        if (command.consented() && !document.getVersion().equals(command.policyVersion())) {
            throw new IllegalArgumentException("현재 이력 활용 정책 버전과 일치하지 않습니다.");
        }
        return update(memberId, document.getId(), command.consented(), ContentLanguage.JAPANESE);
    }

    /**
     * 현재 시행 중인 문서에서 가입 필수가 아닌 선택 문서 추출
     *
     * @return 문서 유형 순서를 유지한 현재 선택 동의 문서 목록
     */
    private List<ConsentDocument> currentOptionalDocuments() {
        return documentQueryService.getCurrentDocuments().stream()
                .filter(document -> !document.isRequired())
                .toList();
    }

    /**
     * 현재 선택 문서 유형별 회원의 최근 결정 이력 구성
     *
     * <p>같은 유형의 문서가 중복 전달되더라도 해당 유형은 한 번만 조회하며,
     * 결정 이력이 없는 유형은 반환 Map에서 제외</p>
     *
     * @param memberId 결정 이력을 조회할 회원 ID
     * @param documents 최신 결정을 확인할 현재 선택 문서 목록
     * @return 문서 유형을 key로 하고 해당 유형의 최근 결정을 value로 하는 Map
     */
    private Map<ConsentType, MemberConsent> latestDecisions(
            UUID memberId,
            List<ConsentDocument> documents
    ) {
        Map<ConsentType, MemberConsent> latest = new EnumMap<>(ConsentType.class);
        documents.stream()
                .map(ConsentDocument::getType)
                .distinct()
                .forEach(type -> latestDecision(memberId, type)
                .ifPresent(consent -> latest.put(type, consent)));
        return latest;
    }

    /**
     * 회원이 지정한 문서 유형에 내린 결정 중 최근 한 건 조회
     *
     * @param memberId 결정 이력을 조회할 회원 ID
     * @param type 조회할 동의 문서 유형
     * @return 최근 결정이 있으면 해당 결정, 없으면 빈 값
     */
    private Optional<MemberConsent> latestDecision(UUID memberId, ConsentType type) {
        return consentRepository.findRecentByMemberIdAndType(
                memberId,
                type,
                PageRequest.of(0, 1)
        ).stream().findFirst();
    }

    /**
     * 조회 또는 변경 대상의 활성 상태 확인과 변경 요청의 회원 행 잠금
     *
     * @param memberId 확인할 회원 ID
     * @param forUpdate 쓰기 잠금이 필요한 변경 요청이면 {@code true}
     * @return 활성 상태가 확인된 회원 프로필
     * @throws NullPointerException 회원 ID가 {@code null}인 경우
     * @throws IllegalArgumentException 회원이 없거나 탈퇴 상태인 경우
     */
    private MemberProfile validateActiveMember(UUID memberId, boolean forUpdate) {
        Objects.requireNonNull(memberId, "회원 ID는 필수입니다.");
        // 변경 요청의 동시 결정 직렬화와 조회 요청의 잠금 비용 회피
        return (forUpdate
                ? memberRepository.findByIdForUpdate(memberId)
                : memberRepository.findById(memberId))
                .filter(MemberProfile::isActive)
                .orElseThrow(() -> new IllegalArgumentException("회원 정보를 찾을 수 없습니다."));
    }

    /**
     * 현재 문서에 요청과 동일한 결정의 기록 여부 확인
     *
     * @param latest 해당 문서 유형의 최근 결정. 결정 이력이 없으면 {@code null}
     * @param document 변경 요청이 가리키는 현재 선택 동의 문서
     * @param decision 새로 기록하려는 동의 또는 거부 결정
     * @return 문서 ID와 결정이 모두 같으면 {@code true}
     */
    private boolean hasSameDecision(
            MemberConsent latest,
            ConsentDocument document,
            MemberConsentDecision decision
    ) {
        return latest != null
                && latest.getDocument().getId().equals(document.getId())
                && latest.getDecision() == decision;
    }

    /**
     * DB 시각 정밀도 안에서 연속 결정이 겹치지 않도록 다음 시각 계산
     *
     * @param latest 해당 유형의 직전 결정. 최초 결정이면 {@code null}
     * @return 서버 현재 시각 또는 직전 결정보다 1마이크로초 뒤인 시각
     */
    private Instant nextDecisionTime(MemberConsent latest) {
        Instant now = clock.instant();
        if (latest == null || now.isAfter(latest.getDecidedAt())) {
            // 최초 결정 또는 정상적으로 전진한 서버 시각의 현재 값 사용
            return now;
        }
        // 동일 시각에서 UUID가 최신 순서를 결정하는 문제 방지
        return latest.getDecidedAt().plusNanos(1_000);
    }

    /**
     * 저장된 최근 결정과 이력 활용 전용 상태를 현재 문서 응답으로 변환
     *
     * <p>최근 결정이 구버전 문서에 대한 값이면 현재 문서에는 아직 결정하지 않은
     * 상태로 처리</p>
     *
     * @param document 응답에 표시할 현재 선택 동의 문서
     * @param latest 해당 문서 유형의 최근 결정. 결정 이력이 없으면 {@code null}
     * @param historyUsageStatus 이력 활용 전용 동의 상태. 다른 유형이면 {@code null}
     * @return 현재 문서 기준의 선택 동의 상태
     */
    private OptionalConsentStatus toStatus(
            ConsentDocument document,
            MemberConsent latest,
            HistoryUsageConsentStatus historyUsageStatus
    ) {
        // 구버전 문서 결정의 현재 문서 동의 승계 방지
        boolean currentDecision = latest != null
                && latest.getDocument().getId().equals(document.getId());
        MemberConsentDecision decision = currentDecision ? latest.getDecision() : null;
        Instant decidedAt = currentDecision ? latest.getDecidedAt() : null;
        return toStatus(document, decision, decidedAt, historyUsageStatus);
    }

    /**
     * 현재 문서, 결정 값과 이력 활용 전용 상태를 선택 동의 응답으로 변환
     *
     * <p>{@link ConsentType#HISTORY_USAGE} 문서는 일반 결정 이력보다 전용 동의 상태를
     * 우선 적용하고 전용 상태의 변경 시각을 응답 결정 시각으로 사용</p>
     *
     * @param document 응답에 표시할 현재 선택 동의 문서
     * @param decision 현재 문서에 기록된 결정. 결정 전이면 {@code null}
     * @param decidedAt 현재 문서의 결정 시각. 결정 전이면 {@code null}
     * @param historyUsageStatus 이력 활용 전용 동의 상태. 다른 유형이면 {@code null}
     * @return 문서 정보와 최종 동의 여부를 포함한 선택 동의 상태
     */
    private OptionalConsentStatus toStatus(
            ConsentDocument document,
            MemberConsentDecision decision,
            Instant decidedAt,
            HistoryUsageConsentStatus historyUsageStatus
    ) {
        boolean agreed = decision == MemberConsentDecision.AGREED;
        if (document.getType() == ConsentType.HISTORY_USAGE
                && historyUsageStatus != null) {
            // 추천과 데이터 삭제가 참조하는 전용 모델을 이력 활용의 최종 기준으로 적용
            agreed = historyUsageStatus.consented()
                    && document.getVersion().equals(
                            historyUsageStatus.currentPolicyVersion()
            );
            if (historyUsageStatus.updatedAt() != null) {
                // 전용 모델의 실제 변경 시각과 API 결정 시각 일치
                decidedAt = historyUsageStatus.updatedAt();
            }
        }
        return new OptionalConsentStatus(
                document.getId(),
                document.getType(),
                document.getVersion(),
                document.getTitle(),
                document.getContentUrl(),
                document.getEffectiveAt(),
                agreed,
                decidedAt
        );
    }
}
