package com.recommendfood.backend.member.internal.repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.recommendfood.backend.member.internal.domain.ConsentDocument;
import com.recommendfood.backend.member.internal.domain.ConsentType;

/**
 * 버전별 약관·개인정보 동의 문서를 저장한다.
 *
 * <p>문서 내용은 수정하지 않고 새 버전으로 추가하며, 유형과 버전의 조합은 유일하다.</p>
 */
public interface ConsentDocumentRepository
        extends JpaRepository<ConsentDocument, UUID> {

    /**
     * 지정한 유형에서 기준 시각까지 시행된 최신 문서를 조회한다.
     *
     * @param type 문서 유형
     * @param effectiveAt 시행 기준 시각
     * @return 현재 시행 중인 최신 문서, 없으면 빈 값
     */
    Optional<ConsentDocument> findFirstByTypeAndEffectiveAtLessThanEqualOrderByEffectiveAtDescCreatedAtDescIdDesc(
            ConsentType type,
            Instant effectiveAt
    );
}
