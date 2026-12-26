package com.recommendfood.backend.member.internal.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MemberConsentTest {

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"other-policy", "wrong-locale", "future"})
    void rejectsPresentationThatDoesNotDescribePolicyAtDecisionTime(String mutation) {
        var document = document(EFFECTIVE_AT);
        org.springframework.test.util.ReflectionTestUtils.setField(document, "id", java.util.UUID.randomUUID());
        var translation = com.recommendfood.backend.support.ConsentTranslationFixture.japanese(document, EFFECTIVE_AT);
        switch (mutation) {
            case "other-policy" -> org.springframework.test.util.ReflectionTestUtils.setField(translation, "documentId", java.util.UUID.randomUUID());
            case "wrong-locale" -> org.springframework.test.util.ReflectionTestUtils.setField(translation, "locale", "ko");
            case "future" -> org.springframework.test.util.ReflectionTestUtils.setField(translation, "publishedAt", DECIDED_AT.plusSeconds(1));
            default -> throw new IllegalArgumentException(mutation);
        }
        assertThatThrownBy(() -> MemberConsent.record(member(), document, MemberConsentDecision.AGREED, DECIDED_AT, translation))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static final Instant EFFECTIVE_AT = Instant.parse("2026-08-06T00:00:00Z");
    private static final Instant DECIDED_AT = Instant.parse("2026-08-06T00:01:00Z");

    @DisplayName("회원의 결정은 제시된 문서 버전과 서버 결정 시각을 보존한다")
    @Test
    void recordCreatesImmutableDecisionHistory() {
        MemberProfile member = member();
        ConsentDocument document = document(EFFECTIVE_AT);

        MemberConsent consent = MemberConsent.record(
                member,
                document,
                MemberConsentDecision.AGREED,
                DECIDED_AT
        );

        assertThat(consent.getMember()).isSameAs(member);
        assertThat(consent.getDocument()).isSameAs(document);
        assertThat(consent.getDecision()).isEqualTo(MemberConsentDecision.AGREED);
        assertThat(consent.getDecidedAt()).isEqualTo(DECIDED_AT);
    }

    @DisplayName("시행 전 문서에 대한 결정은 기록할 수 없다")
    @Test
    void recordRejectsDocumentBeforeEffectiveTime() {
        ConsentDocument document = document(DECIDED_AT.plusSeconds(1));

        assertThatThrownBy(() -> MemberConsent.record(
                member(),
                document,
                MemberConsentDecision.AGREED,
                DECIDED_AT
        )).isInstanceOf(IllegalArgumentException.class)
                .hasMessage("시행 전 동의 문서에는 결정할 수 없습니다.");
    }

    @DisplayName("회원 동의 이력은 회원과 문서와 결정과 시각을 모두 요구한다")
    @Test
    void recordValidatesRequiredValues() {
        ConsentDocument document = document(EFFECTIVE_AT);

        assertThatThrownBy(() -> MemberConsent.record(
                null,
                document,
                MemberConsentDecision.AGREED,
                DECIDED_AT
        )).isInstanceOf(NullPointerException.class)
                .hasMessage("동의 회원은 필수입니다.");
        assertThatThrownBy(() -> MemberConsent.record(
                member(),
                null,
                MemberConsentDecision.AGREED,
                DECIDED_AT
        )).isInstanceOf(NullPointerException.class)
                .hasMessage("동의 문서는 필수입니다.");
        assertThatThrownBy(() -> MemberConsent.record(
                member(),
                document,
                null,
                DECIDED_AT
        )).isInstanceOf(NullPointerException.class)
                .hasMessage("동의 결정은 필수입니다.");
        assertThatThrownBy(() -> MemberConsent.record(
                member(),
                document,
                MemberConsentDecision.AGREED,
                null
        )).isInstanceOf(NullPointerException.class)
                .hasMessage("동의 결정 시각은 필수입니다.");
    }

    @DisplayName("문서 시행 시각과 같은 시점의 거부 결정도 이력으로 기록한다")
    @Test
    void recordAcceptsDeclinedDecisionAtEffectiveTime() {
        ConsentDocument document = document(EFFECTIVE_AT);

        MemberConsent consent = MemberConsent.record(
                member(),
                document,
                MemberConsentDecision.DECLINED,
                EFFECTIVE_AT
        );

        assertThat(consent.getDecision()).isEqualTo(MemberConsentDecision.DECLINED);
        assertThat(consent.getDecidedAt()).isEqualTo(EFFECTIVE_AT);
    }

    private MemberProfile member() {
        return MemberProfile.create(
                "google",
                "consent-domain-test",
                null,
                null
        );
    }

    private ConsentDocument document(Instant effectiveAt) {
        return ConsentDocument.create(
                ConsentType.HISTORY_USAGE,
                "privacy-v2",
                "검색·행동 이력 활용",
                false,
                effectiveAt,
                "https://meochuri.xyz/privacy/history-usage/privacy-v2",
                "a".repeat(64),
                EFFECTIVE_AT.minusSeconds(1)
        );
    }
}
