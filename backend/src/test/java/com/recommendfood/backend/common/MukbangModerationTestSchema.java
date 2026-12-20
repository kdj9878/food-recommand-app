package com.recommendfood.backend.common;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.autoconfigure.flyway.FlywayMigrationStrategy;
import org.springframework.context.annotation.Bean;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

/** V31 데이터 fixture를 유지하면서 현재 영상 엔티티의 V38·V39 스키마 확장만 적용한다. */
@TestConfiguration
public class MukbangModerationTestSchema {
    @Bean
    FlywayMigrationStrategy moderationFixtureMigration() {
        return flyway -> {
            flyway.migrate();
            new ResourceDatabasePopulator(new ClassPathResource("db/migration/V38__add_mukbang_video_moderation.sql"))
                    .execute(flyway.getConfiguration().getDataSource());
            new ResourceDatabasePopulator(new ClassPathResource("db/migration/V39__add_mukbang_automatic_screening.sql"))
                    .execute(flyway.getConfiguration().getDataSource());
        };
    }
}
