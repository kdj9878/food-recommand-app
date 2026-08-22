package com.recommendfood.backend.member.internal.repository;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

import com.recommendfood.backend.member.internal.domain.ConsentDocument;
import com.recommendfood.backend.member.internal.domain.ConsentType;

import jakarta.persistence.EntityManager;

/** 현재 시행 중인 최신 동의 문서를 조회하는 커스텀 Repository 구현 */
public class ConsentDocumentRepositoryCustomImpl
        implements ConsentDocumentRepositoryCustom {

    private final EntityManager entityManager;

    public ConsentDocumentRepositoryCustomImpl(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public Optional<ConsentDocument> findCurrentByType(
            ConsentType type,
            Instant asOf
    ) {
        Objects.requireNonNull(type, "동의 문서 유형은 필수입니다.");
        Objects.requireNonNull(asOf, "동의 문서 시행 기준 시각은 필수입니다.");
        return entityManager.createQuery("""
                        select document
                        from ConsentDocument document
                        where document.type = :type
                          and document.effectiveAt <= :asOf
                        order by document.effectiveAt desc,
                                 document.createdAt desc,
                                 document.id desc
                        """, ConsentDocument.class)
                .setParameter("type", type)
                .setParameter("asOf", asOf)
                .setMaxResults(1)
                .getResultStream()
                .findFirst();
    }
}
