package com.recommendfood.backend.member.internal.repository;

import java.time.Instant;
import java.util.Objects;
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
public interface ConsentDocumentRepository extends JpaRepository<ConsentDocument, UUID> {

    /**
     * 기준 시각에 시행 중인 문서 중 시행 시각, 생성 시각, ID 내림차순의 첫 문서를 조회한다.
     *
     * @param type 문서 유형
     * @param asOf 시행 여부를 판단할 UTC 기준 시각
     * @return 현재 문서, 없으면 빈 값
     * @throws NullPointerException 유형 또는 기준 시각이 {@code null}인 경우
     */
    default Optional<ConsentDocument> findCurrentByType(ConsentType type, Instant asOf) {
        Objects.requireNonNull(type, "동의 문서 유형은 필수입니다.");
        Objects.requireNonNull(asOf, "동의 문서 시행 기준 시각은 필수입니다.");
        return findFirstByTypeAndEffectiveAtLessThanEqualOrderByEffectiveAtDescCreatedAtDescIdDesc(type, asOf);
    }

    /**
     * 시행·생성 시각이 같을 때 ID 내림차순으로 한 건을 제한하는 파생 조회.
     *
     * @param type 문서 유형
     * @param asOf 시행 여부를 판단할 UTC 기준 시각
     * @return 정렬상 첫 문서, 없으면 빈 값
     */
    Optional<ConsentDocument> findFirstByTypeAndEffectiveAtLessThanEqualOrderByEffectiveAtDescCreatedAtDescIdDesc(
            ConsentType type, Instant asOf);
}
