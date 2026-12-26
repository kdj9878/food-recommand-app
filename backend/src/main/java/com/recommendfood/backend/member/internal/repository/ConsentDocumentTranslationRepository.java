package com.recommendfood.backend.member.internal.repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.repository.Repository;
import com.recommendfood.backend.member.internal.domain.ConsentDocumentTranslation;

/** 정책별 불변 일본어 게시본의 조회 전용 저장소. */
public interface ConsentDocumentTranslationRepository extends Repository<ConsentDocumentTranslation, UUID> {
    /**
     * 현재 공개된 일본어 전문을 조회한다.
     * @param documentId 같은 동의를 공유할 정책 문서 ID
     * @param locale 정규화한 표시 언어 ja
     * @param asOf 공개 여부를 판단할 UTC 시각
     * @return 공개된 번역본 또는 빈 값
     */
    Optional<ConsentDocumentTranslation> findByDocumentIdAndLocaleAndPublishedAtLessThanEqual(
            UUID documentId, String locale, Instant asOf);
}
