package com.recommendfood.backend.common;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.autoconfigure.flyway.FlywayMigrationStrategy;
import org.springframework.context.annotation.Bean;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

/** V31 데이터 fixture를 유지하면서 현재 영상·일본어 콘텐츠 스키마 확장을 적용한다. */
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
            new ResourceDatabasePopulator(new ClassPathResource("db/migration/V41__add_japanese_update_translations.sql"))
                    .execute(flyway.getConfiguration().getDataSource());
            new ResourceDatabasePopulator(new ClassPathResource("db/migration/V42__add_consent_document_presentations.sql"))
                    .execute(flyway.getConfiguration().getDataSource());
        };
    }
}
