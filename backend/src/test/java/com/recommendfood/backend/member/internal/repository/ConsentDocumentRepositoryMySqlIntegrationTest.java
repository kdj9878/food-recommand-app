package com.recommendfood.backend.member.internal.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import com.recommendfood.backend.member.internal.domain.ConsentDocument;
import com.recommendfood.backend.member.internal.domain.ConsentType;

@DataJpaTest(properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@Testcontainers(disabledWithoutDocker = true)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class ConsentDocumentRepositoryMySqlIntegrationTest {

    private static final Instant EFFECTIVE_AT = Instant.parse("2026-08-31T15:00:00Z");
    private static final String CONTENT_HASH = "a".repeat(64);

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse("mysql:8.4")
    ).withDatabaseName("consent_document_test");

    @DynamicPropertySource
    static void configureDataSource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.datasource.driver-class-name", MYSQL::getDriverClassName);
    }

    @Autowired
    private ConsentDocumentRepository consentDocumentRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @DisplayName("한국 시간 9월 1일 0시는 UTC 8월 31일 15시부터 현재 문서로 선택한다")
    @Test
    void selectsKoreaPolicyDocumentAtConvertedUtcInstant() {
        saveDocument("previous", EFFECTIVE_AT.minusSeconds(1));
        saveDocument("2026-09-01", EFFECTIVE_AT);

        assertThat(consentDocumentRepository.findCurrentByType(
                ConsentType.SERVICE_TERMS,
                EFFECTIVE_AT.minusNanos(1_000)
        ))
                .get()
                .extracting(ConsentDocument::getVersion)
                .isEqualTo("previous");
        assertThat(consentDocumentRepository.findCurrentByType(
                ConsentType.SERVICE_TERMS,
                EFFECTIVE_AT
        ))
                .get()
                .extracting(ConsentDocument::getVersion)
                .isEqualTo("2026-09-01");

        String storedEffectiveAt = jdbcTemplate.queryForObject(
                """
                        select date_format(effective_at, '%Y-%m-%d %H:%i:%s.%f')
                        from consent_documents
                        where document_version = '2026-09-01'
                        """,
                String.class
        );
        assertThat(storedEffectiveAt).isEqualTo("2026-08-31 15:00:00.000000");
    }

    @DisplayName("현재 문서는 유형과 시행 경계를 제한하고 시행 시각을 우선한다")
    @Test
    void filtersTypeAndEffectiveTimeBeforeOrdering() {
        saveDocument(ConsentType.SERVICE_TERMS, "older", EFFECTIVE_AT.minusSeconds(1), EFFECTIVE_AT);
        var current = saveDocument(ConsentType.SERVICE_TERMS, "current", EFFECTIVE_AT, EFFECTIVE_AT.minusSeconds(60));
        saveDocument(ConsentType.SERVICE_TERMS, "future", EFFECTIVE_AT.plusSeconds(1), EFFECTIVE_AT);
        saveDocument(ConsentType.PRIVACY_PROCESSING, "other-type", EFFECTIVE_AT, EFFECTIVE_AT);

        assertThat(consentDocumentRepository.findCurrentByType(ConsentType.SERVICE_TERMS, EFFECTIVE_AT))
                .contains(current);
        assertThat(consentDocumentRepository.findCurrentByType(ConsentType.SERVICE_TERMS, EFFECTIVE_AT.minusSeconds(2)))
                .isEmpty();
    }

    @DisplayName("시행 시각이 같으면 생성 시각과 UUID 내림차순으로 한 건만 선택한다")
    @Test
    void breaksEffectiveTimeTiesByCreationTimeThenId() {
        saveDocument(ConsentType.SERVICE_TERMS, "older-creation", EFFECTIVE_AT, EFFECTIVE_AT.minusSeconds(1));
        var first = saveDocument(ConsentType.SERVICE_TERMS, "first", EFFECTIVE_AT, EFFECTIVE_AT);
        var second = saveDocument(ConsentType.SERVICE_TERMS, "second", EFFECTIVE_AT, EFFECTIVE_AT);
        // MySQL BINARY(16)의 unsigned 바이트 정렬과 같은 UUID 문자열 비교
        var expected = List.of(first, second).stream()
                .max(Comparator.comparing(document -> document.getId().toString()))
                .orElseThrow();

        assertThat(consentDocumentRepository.findCurrentByType(ConsentType.SERVICE_TERMS, EFFECTIVE_AT))
                .contains(expected);
    }

    @DisplayName("유형이나 기준 시각이 없으면 기존 필수 입력 오류를 유지한다")
    @Test
    void rejectsMissingQueryInputs() {
        assertThatThrownBy(() -> consentDocumentRepository.findCurrentByType(null, EFFECTIVE_AT))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("동의 문서 유형은 필수입니다.");
        assertThatThrownBy(() -> consentDocumentRepository.findCurrentByType(ConsentType.SERVICE_TERMS, null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("동의 문서 시행 기준 시각은 필수입니다.");
    }

    private ConsentDocument saveDocument(String version, Instant effectiveAt) {
        return saveDocument(ConsentType.SERVICE_TERMS, version, effectiveAt, effectiveAt.minusSeconds(60));
    }

    private ConsentDocument saveDocument(ConsentType type, String version, Instant effectiveAt, Instant createdAt) {
        return consentDocumentRepository.saveAndFlush(ConsentDocument.create(
                type,
                version,
                version,
                true,
                effectiveAt,
                "https://meochuri.xyz/legal/terms/" + version,
                CONTENT_HASH,
                createdAt
        ));
    }
}
