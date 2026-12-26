package com.recommendfood.backend.support;

import java.time.Instant;
import java.util.UUID;
import org.springframework.beans.BeanUtils;
import org.springframework.test.util.ReflectionTestUtils;
import com.recommendfood.backend.member.internal.domain.ConsentDocument;
import com.recommendfood.backend.member.internal.domain.ConsentDocumentTranslation;

/** 마이그레이션으로만 게시하는 불변 번역본의 테스트 전용 fixture. */
public final class ConsentTranslationFixture {
    private ConsentTranslationFixture() { }

    public static ConsentDocumentTranslation japanese(ConsentDocument document, Instant publishedAt) {
        var translation = BeanUtils.instantiateClass(ConsentDocumentTranslation.class);
        ReflectionTestUtils.setField(translation, "id", UUID.randomUUID());
        ReflectionTestUtils.setField(translation, "documentId", document.getId());
        ReflectionTestUtils.setField(translation, "locale", "ja");
        ReflectionTestUtils.setField(translation, "title", "日本語の文書");
        ReflectionTestUtils.setField(translation, "contentUrl", "https://example.test/legal/ja/" + document.getVersion());
        ReflectionTestUtils.setField(translation, "contentHash", "b".repeat(64));
        ReflectionTestUtils.setField(translation, "publishedAt", publishedAt);
        return translation;
    }
}
