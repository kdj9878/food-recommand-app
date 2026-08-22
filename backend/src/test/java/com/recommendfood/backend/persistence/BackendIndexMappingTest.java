package com.recommendfood.backend.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.recommendfood.backend.likes.internal.domain.LikedFood;
import com.recommendfood.backend.member.internal.domain.ConsentDocument;
import com.recommendfood.backend.member.internal.domain.MemberConsent;
import com.recommendfood.backend.member.internal.domain.MemberProfile;
import com.recommendfood.backend.member.internal.domain.MemberRefreshToken;

import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

class BackendIndexMappingTest {

    @Test
    @DisplayName("회원 SSO 계정 식별용 유일성 제약을 매핑한다")
    void mapsMemberProfileSsoConstraint() {
        assertUniqueConstraint(
                MemberProfile.class,
                "uk_member_profile_sso_account",
                "sso_provider",
                "sso_external_id"
        );
    }

    @Test
    @DisplayName("탈퇴 회원 tombstone 보존 배치 조회 인덱스를 매핑한다")
    void mapsMemberProfileTombstoneRetentionIndex() {
        assertIndex(
                MemberProfile.class,
                "idx_member_profile_tombstone_retention",
                "status, withdrawn_at, id"
        );
    }

    @Test
    @DisplayName("리프레시 토큰 조회와 세션 패밀리 폐기용 인덱스를 매핑한다")
    void mapsRefreshTokenIndexes() {
        assertIndex(
                MemberRefreshToken.class,
                "idx_member_refresh_token_member",
                "member_id"
        );
        assertIndex(
                MemberRefreshToken.class,
                "idx_member_refresh_token_family",
                "token_family_id"
        );
        assertIndex(
                MemberRefreshToken.class,
                "idx_member_refresh_token_retention",
                "expires_at, revoked_at, id"
        );
        assertUniqueConstraint(
                MemberRefreshToken.class,
                "uk_member_refresh_token_hash",
                "token_hash"
        );
    }

    @Test
    @DisplayName("회원별 좋아요 목록 정렬 인덱스와 중복 방지 제약을 매핑한다")
    void mapsLikedFoodIndexes() {
        assertIndex(
                LikedFood.class,
                "idx_liked_food_member_created",
                "member_id, created_at, id"
        );
        assertUniqueConstraint(
                LikedFood.class,
                "uk_liked_food_member_food",
                "member_id",
                "food_id"
        );
    }

    @Test
    @DisplayName("동의 문서 최신 버전 조회 인덱스와 유형·버전 유일성 제약을 매핑한다")
    void mapsConsentDocumentIndexes() {
        assertIndex(
                ConsentDocument.class,
                "idx_consent_document_type_effective",
                "consent_type, effective_at, id"
        );
        assertUniqueConstraint(
                ConsentDocument.class,
                "uk_consent_document_type_version",
                "consent_type",
                "document_version"
        );
    }

    @Test
    @DisplayName("회원과 문서별 동의 이력 조회 인덱스를 매핑한다")
    void mapsMemberConsentIndexes() {
        assertIndex(
                MemberConsent.class,
                "idx_member_consent_member_decided",
                "member_id, decided_at, id"
        );
        assertIndex(
                MemberConsent.class,
                "idx_member_consent_document_decided",
                "consent_document_id, decided_at, id"
        );
    }

    private void assertIndex(Class<?> entityType, String indexName, String columnList) {
        Table table = entityType.getAnnotation(Table.class);

        assertThat(table).isNotNull();
        assertThat(Arrays.stream(table.indexes())
                .filter(index -> index.name().equals(indexName)))
                .singleElement()
                .extracting(Index::columnList)
                .isEqualTo(columnList);
    }

    private void assertUniqueConstraint(
            Class<?> entityType,
            String constraintName,
            String... columnNames
    ) {
        Table table = entityType.getAnnotation(Table.class);

        assertThat(table).isNotNull();
        assertThat(Arrays.stream(table.uniqueConstraints())
                .filter(constraint -> constraint.name().equals(constraintName)))
                .singleElement()
                .extracting(UniqueConstraint::columnNames)
                .isEqualTo(columnNames);
    }
}
