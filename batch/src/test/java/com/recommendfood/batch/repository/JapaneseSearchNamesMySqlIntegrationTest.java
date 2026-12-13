package com.recommendfood.batch.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import com.recommendfood.common.domain.Food;

@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers(disabledWithoutDocker = true)
class JapaneseSearchNamesMySqlIntegrationTest {
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4");
    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.datasource.driver-class-name", MYSQL::getDriverClassName);
    }
    @Autowired FoodRepository repository;
    @Autowired DataSource source;

    @Test
    void projectsExactBinaryTermsAndKeepsAllCandidatesForAmbiguityDetection() {
        var jdbc = new JdbcTemplate(source);
        jdbc.execute("""
                CREATE TABLE food_search_terms(food_id BIGINT NOT NULL,
                locale VARCHAR(8) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
                normalized_term VARCHAR(400) COLLATE utf8mb4_bin NOT NULL,
                PRIMARY KEY(locale,normalized_term,food_id)) DEFAULT CHARSET=utf8mb4
                """);
        Food first = repository.saveAndFlush(Food.create("음식1", "first", "JP", "RICE", "요약", "설명", List.of("RICE")));
        Food second = repository.saveAndFlush(Food.create("음식2", "second", "JP", "RICE", "요약", "설명", List.of("RICE")));
        jdbc.update("INSERT INTO food_search_terms VALUES (?,'ja','すし'),(?,'ja','すし'),(?,'ja','すじ')", first.getId(), second.getId(), first.getId());
        var shared = repository.findJapaneseNamesIn(List.of("すし"));
        assertThat(shared).extracting(FoodRepository.JapaneseNameMatch::getFoodId).containsExactlyInAnyOrder(first.getId(), second.getId());
        assertThat(shared).extracting(FoodRepository.JapaneseNameMatch::getNormalizedTerm).containsOnly("すし");
        assertThat(repository.findJapaneseNamesIn(List.of("すじ"))).extracting(FoodRepository.JapaneseNameMatch::getFoodId).containsExactly(first.getId());
        assertThat(repository.findJapaneseNamesIn(List.of("す"))).isEmpty();
    }
}
