package com.recommendfood.batch.config;

import javax.sql.DataSource;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.context.ContextConfiguration;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/** 동일한 Job 생명주기·페이지 처리·실패 복구를 MySQL 8.4에서도 검증한다. */
@Testcontainers
@ContextConfiguration(
        classes = FoodSearchPreferenceAggregationJobMySqlIntegrationTest.MySqlConfig.class,
        inheritLocations = false
)
class FoodSearchPreferenceAggregationJobMySqlIntegrationTest
        extends FoodSearchPreferenceAggregationJobIntegrationTest {

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>(DockerImageName.parse("mysql:8.4"))
            .withDatabaseName("preference_job_test");

    @Configuration
    static class MySqlConfig extends Config {
        @Override
        @Bean
        DataSource dataSource() {
            var dataSource = new DriverManagerDataSource(
                    MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
            new ResourceDatabasePopulator(new ClassPathResource(
                    "org/springframework/batch/core/schema-mysql.sql")).execute(dataSource);
            new ResourceDatabasePopulator(new org.springframework.core.io.FileSystemResource(
                    "../backend/src/main/resources/db/migration/V18__create_batch_step_processing_results.sql"))
                    .execute(dataSource);
            return dataSource;
        }
    }
}
