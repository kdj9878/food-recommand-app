package com.recommendfood.backend.member.internal.repository;

import java.time.Instant;
import java.util.Optional;

import com.recommendfood.backend.member.internal.domain.ConsentDocument;
import com.recommendfood.backend.member.internal.domain.ConsentType;

/** 동의 문서의 시행 시각과 정렬 정책을 캡슐화한 조회 계약 */
public interface ConsentDocumentRepositoryCustom {

    /**
     * 지정한 유형에서 기준 시각에 시행 중인 최신 문서를 조회한다.
     *
     * @param type 문서 유형
     * @param asOf 시행 여부를 판단할 기준 시각
     * @return 기준 시각에 적용되는 최신 문서, 없으면 빈 값
     */
    Optional<ConsentDocument> findCurrentByType(ConsentType type, Instant asOf);
}
