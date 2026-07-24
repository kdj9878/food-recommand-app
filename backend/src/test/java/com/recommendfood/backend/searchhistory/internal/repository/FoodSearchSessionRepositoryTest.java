package com.recommendfood.backend.searchhistory.internal.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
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

    @DisplayName("애플리케이션에서 할당한 UUID로 신규 검색 세션을 저장한다")
    @Test
    void persistsSessionWithAssignedId() {
        UUID sessionId = UUID.randomUUID();
        FoodSearchSession session = FoodSearchSession.create(
                sessionId,
                UUID.randomUUID(),
                "라멘",
                List.of("JP"),
                List.of("NOODLE"),
                List.of("HOT"),
                5,
                Instant.parse("2026-07-25T12:00:00Z")
        );

        repository.saveAndFlush(session);

        assertThat(session.getId()).isEqualTo(sessionId);
        assertThat(session.isNew()).isFalse();
        assertThat(repository.findById(sessionId)).contains(session);
    }
}
