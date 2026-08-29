package com.recommendfood.backend.member.internal.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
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

    private void saveDocument(String version, Instant effectiveAt) {
        consentDocumentRepository.saveAndFlush(ConsentDocument.create(
                ConsentType.SERVICE_TERMS,
                version,
                version,
                true,
                effectiveAt,
                "https://meochuri.xyz/legal/terms/" + version,
                CONTENT_HASH,
                effectiveAt.minusSeconds(60)
        ));
    }
}
