package com.recommendfood.backend.member.internal.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.recommendfood.backend.member.internal.domain.ConsentDocument;

/**
 * 버전별 약관·개인정보 동의 문서를 저장한다.
 *
 * <p>문서 내용은 수정하지 않고 새 버전으로 추가하며, 유형과 버전의 조합은 유일하다.</p>
 */
public interface ConsentDocumentRepository
        extends JpaRepository<ConsentDocument, UUID>,
                ConsentDocumentRepositoryCustom {
}
