package com.recommendfood.backend.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.support.EncodedResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class SearchLoadTestFixtureMySqlIntegrationTest {
    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4");

    @TempDir Path temporary;

    @Test
    void generatedFixtureUsesRealSchemaAndExistingJwtVerification() throws Exception {
        var output = temporary.resolve("bundle");
        var process = new ProcessBuilder("python3", "../scripts/prepare_search_load_test.py",
                "--output", output.toString(), "--members", "3", "--policy-version", "2026-09-01",
                "--issued-at", "2026-11-26T00:00:00Z").redirectErrorStream(true).start();
        assertThat(process.waitFor(20, TimeUnit.SECONDS)).isTrue();
        assertThat(process.exitValue()).isZero();
        var source = new DriverManagerDataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        // 운영 카탈로그 원문이 필요한 게시 SQL은 전용 게시 테스트에서 검증
        Flyway.configure().dataSource(source).locations("classpath:db/migration").target("31").load().migrate();
        try (var connection = source.getConnection()) {
            ScriptUtils.executeSqlScript(connection, new EncodedResource(
                    new FileSystemResource(output.resolve("fixtures.sql")), StandardCharsets.UTF_8));
        }
        var jdbc = new JdbcTemplate(source);
        assertThat(jdbc.queryForObject("select count(*) from member_profiles where status='ACTIVE'", Integer.class))
                .isEqualTo(4);
        assertThat(jdbc.queryForObject("select count(*) from member_history_usage_consents "
                + "where state='CONSENTED' and policy_version='2026-09-01'", Integer.class)).isEqualTo(3);
        assertThat(jdbc.queryForObject("select count(*) from member_history_usage_consents "
                + "where state='WITHDRAWN' and withdrawn_at is not null", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(distinct member_id) from member_consents "
                + "where decision='AGREED'", Integer.class)).isEqualTo(4);
        assertThat(jdbc.queryForObject("select count(*) from member_consents c join consent_documents d "
                + "on d.id=c.consent_document_id where d.document_version='2026-10-27' "
                + "and d.required=b'1' and c.decision='AGREED'", Integer.class)).isEqualTo(8);
        var mapper = new ObjectMapper();
        var dataset = mapper.readTree(output.resolve("testdata.json").toFile());
        var history = new ProcessBuilder("python3", "-c", """
                import importlib.util,json,sys
                from pathlib import Path
                from datetime import datetime,timezone
                spec=importlib.util.spec_from_file_location('stack','../deploy/load-test-stack.py')
                stack=importlib.util.module_from_spec(spec)
                spec.loader.exec_module(stack)
                bundle=Path(sys.argv[1])
                with (bundle/'history.sql').open('x') as stream:
                    stream.write(stack.history_sql(json.loads((bundle/'testdata.json').read_text())))
                spec=importlib.util.spec_from_file_location('fixture','../scripts/prepare_search_load_test.py')
                fixture=importlib.util.module_from_spec(spec)
                spec.loader.exec_module(fixture)
                data=json.loads((bundle/'testdata.json').read_text())
                with (bundle/'required-consents.sql').open('x') as stream:
                    stream.write(fixture.required_consents_sql(data,datetime.fromtimestamp(data['issuedAt'],timezone.utc)))
                """, output.toString()).redirectErrorStream(true).start();
        assertThat(history.waitFor(20, TimeUnit.SECONDS)).isTrue();
        assertThat(history.exitValue()).isZero();
        try (var connection = source.getConnection()) {
            ScriptUtils.executeSqlScript(connection, new EncodedResource(
                    new FileSystemResource(output.resolve("history.sql")), StandardCharsets.UTF_8));
            for (int attempt = 0; attempt < 2; attempt++) {
                ScriptUtils.executeSqlScript(connection, new EncodedResource(
                        new FileSystemResource(output.resolve("required-consents.sql")), StandardCharsets.UTF_8));
            }
        }
        assertThat(jdbc.queryForObject("select count(*) from member_consents", Integer.class)).isEqualTo(8);
        assertThat(jdbc.queryForObject("select count(*) from food_search_sessions", Integer.class)).isEqualTo(3000);
        assertThat(jdbc.queryForObject("select count(distinct member_id) from food_search_sessions", Integer.class)).isEqualTo(3);
        String secret = Files.readAllLines(output.resolve("backend-auth.env")).getFirst().substring("JWT_SECRET=".length());
        var service = new JwtTokenService(mapper, Clock.fixed(Instant.parse("2026-11-26T00:00:00Z"), ZoneOffset.UTC),
                new AuthProperties(secret, Duration.ofMinutes(30), Duration.ofDays(30)));
        for (var member : dataset.get("members")) {
            assertThat(service.extractMemberId("Bearer " + member.get("token").asText()))
                    .isEqualTo(UUID.fromString(member.get("memberId").asText()));
        }
        var wrongKey = new JwtTokenService(mapper, Clock.fixed(Instant.parse("2026-11-26T00:00:00Z"), ZoneOffset.UTC),
                new AuthProperties("different-test-key", Duration.ofMinutes(30), Duration.ofDays(30)));
        assertThatThrownBy(() -> wrongKey.extractMemberId("Bearer " + dataset.get("members").get(0).get("token").asText()))
                .isInstanceOf(ApiAuthenticationException.class);
        var expired = new JwtTokenService(mapper, Clock.fixed(Instant.parse("2026-11-26T04:00:00Z"), ZoneOffset.UTC),
                new AuthProperties(secret, Duration.ofMinutes(30), Duration.ofDays(30)));
        assertThatThrownBy(() -> expired.extractMemberId("Bearer " + dataset.get("members").get(0).get("token").asText()))
                .isInstanceOf(ApiAuthenticationException.class);
        try (var connection = source.getConnection()) {
            ScriptUtils.executeSqlScript(connection, new EncodedResource(
                    new FileSystemResource(output.resolve("verification.sql")), StandardCharsets.UTF_8));
        }
    }
}
