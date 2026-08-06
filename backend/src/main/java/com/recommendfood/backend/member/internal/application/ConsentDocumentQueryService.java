package com.recommendfood.backend.member.internal.application;

import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.recommendfood.backend.member.internal.domain.ConsentDocument;
import com.recommendfood.backend.member.internal.domain.ConsentType;
import com.recommendfood.backend.member.internal.repository.ConsentDocumentRepository;

/**
 * 회원에게 제시할 현재 개인정보 동의 문서를 조회한다.
 */
@Service
@Transactional(readOnly = true)
public class ConsentDocumentQueryService {

    private final ConsentDocumentRepository consentDocumentRepository;
    private final Clock clock;

    /**
     * 현재 동의 문서 조회에 필요한 의존성을 초기화한다.
     *
     * @param consentDocumentRepository 버전별 동의 문서 저장소
     * @param clock 시행 여부 판단에 사용할 서버 시계
     */
    public ConsentDocumentQueryService(
            ConsentDocumentRepository consentDocumentRepository,
            Clock clock
    ) {
        this.consentDocumentRepository = consentDocumentRepository;
        this.clock = clock;
    }

    /**
     * 현재 시행 중인 문서를 유형별로 한 건씩 반환한다.
     *
     * <p>같은 유형에 여러 버전이 있으면 시행 시각이 가장 최근인 문서를 선택한다.
     * 아직 시행되지 않은 미래 문서는 반환하지 않는다.</p>
     *
     * @return 문서 유형 순서로 정렬된 현재 동의 문서 목록
     */
    public List<ConsentDocument> getCurrentDocuments() {
        Instant now = Instant.now(clock);
        return Arrays.stream(ConsentType.values())
                .map(type -> consentDocumentRepository
                        .findFirstByTypeAndEffectiveAtLessThanEqualOrderByEffectiveAtDescCreatedAtDescIdDesc(
                                type,
                                now
                        ))
                .flatMap(Optional::stream)
                .toList();
    }
}
