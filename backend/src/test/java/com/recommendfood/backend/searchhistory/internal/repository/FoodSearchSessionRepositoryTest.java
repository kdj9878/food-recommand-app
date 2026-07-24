package com.recommendfood.backend.searchhistory.internal.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.recommendfood.backend.searchhistory.internal.domain.FoodSearchSession;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers(disabledWithoutDocker = true)
class FoodSearchSessionRepositoryTest {

    private static final UUID MEMBER_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID OTHER_MEMBER_ID =
            UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final Instant NOW = Instant.parse("2026-07-24T12:00:00Z");

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("recommend_food_test")
            .withUsername("test")
            .withPassword("test");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.datasource.driver-class-name", MYSQL::getDriverClassName);
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
    }

    @Autowired
    FoodSearchSessionRepository repository;

    @DisplayName("5분 이내의 동일 검색 조건 중 가장 최근 세션을 조회한다")
    @Test
    void findsLatestDuplicateWithinThreshold() {
        FoodSearchSession oldSession = session(NOW.minusSeconds(360));
        FoodSearchSession recentSession = session(NOW.minusSeconds(60));
        repository.saveAllAndFlush(List.of(oldSession, recentSession));

        Optional<FoodSearchSession> found =
                repository.findLatestDuplicate(
                        MEMBER_ID,
                        recentSession.getConditionFingerprint(),
                        NOW.minusSeconds(300)
                );

        assertThat(found).contains(recentSession);
    }

    @DisplayName("기준 시각 이후에 동일 검색 조건이 없으면 빈 결과를 반환한다")
    @Test
    void returnsEmptyWhenDuplicateIsExpired() {
        FoodSearchSession expiredSession = session(NOW.minusSeconds(301));
        repository.saveAndFlush(expiredSession);

        Optional<FoodSearchSession> found =
                repository.findLatestDuplicate(
                        MEMBER_ID,
                        expiredSession.getConditionFingerprint(),
                        NOW.minusSeconds(300)
                );

        assertThat(found).isEmpty();
    }

    @DisplayName("기준 시각과 정확히 같은 검색 세션도 중복 조회 범위에 포함한다")
    @Test
    void includesSessionAtThreshold() {
        FoodSearchSession thresholdSession = session(MEMBER_ID, "라멘", NOW.minusSeconds(300));
        repository.saveAndFlush(thresholdSession);

        Optional<FoodSearchSession> found =
                repository.findLatestDuplicate(
                        MEMBER_ID,
                        thresholdSession.getConditionFingerprint(),
                        NOW.minusSeconds(300)
                );

        assertThat(found).contains(thresholdSession);
    }

    @DisplayName("검색 조건이 같아도 다른 회원의 세션은 조회하지 않는다")
    @Test
    void isolatesSearchSessionsByMember() {
        FoodSearchSession otherMemberSession = session(OTHER_MEMBER_ID, "라멘", NOW.minusSeconds(60));
        repository.saveAndFlush(otherMemberSession);

        Optional<FoodSearchSession> found =
                repository.findLatestDuplicate(
                        MEMBER_ID,
                        otherMemberSession.getConditionFingerprint(),
                        NOW.minusSeconds(300)
                );

        assertThat(found).isEmpty();
    }

    @DisplayName("회원과 검색 시각이 같아도 검색 조건 지문이 다르면 조회하지 않는다")
    @Test
    void isolatesSearchSessionsByFingerprint() {
        FoodSearchSession savedSession = session(MEMBER_ID, "라멘", NOW.minusSeconds(60));
        FoodSearchSession differentCondition = session(MEMBER_ID, "우동", NOW.minusSeconds(60));
        repository.saveAndFlush(savedSession);

        Optional<FoodSearchSession> found =
                repository.findLatestDuplicate(
                        MEMBER_ID,
                        differentCondition.getConditionFingerprint(),
                        NOW.minusSeconds(300)
                );

        assertThat(found).isEmpty();
    }

    private FoodSearchSession session(Instant searchedAt) {
        return session(MEMBER_ID, "라멘", searchedAt);
    }

    private FoodSearchSession session(UUID memberId, String query, Instant searchedAt) {
        return FoodSearchSession.create(
                memberId,
                query,
                List.of("JP"),
                List.of("NOODLE"),
                List.of("HOT"),
                5,
                searchedAt
        );
    }
}
