package com.recommendfood.batch.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;

import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

/**
 * 배치 운영 프로필의 스키마 초기화 및 검증 설정을 확인한다.
 */
class ProductionSchemaValidationConfigurationTest {

    @Test
    void productionProfileValidatesApplicationSchemaWithoutChangingIt()
            throws IOException {
        PropertySource<?> properties = loadProductionProperties();

        assertThat(properties.getProperty("spring.jpa.hibernate.ddl-auto"))
                .isEqualTo("validate");
    }

    @Test
    void productionProfileDoesNotInitializeSpringBatchSchema() throws IOException {
        PropertySource<?> properties = loadProductionProperties();

        assertThat(properties.getProperty("spring.batch.jdbc.initialize-schema"))
                .isEqualTo("never");
    }

    private PropertySource<?> loadProductionProperties() throws IOException {
        return new YamlPropertySourceLoader()
                .load(
                        "application-prod",
                        new ClassPathResource("application-prod.yml")
                )
                .getFirst();
    }
}
