package com.recommendfood.backend.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;

import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

/**
 * 백엔드 운영 프로필의 스키마 검증 설정을 확인한다.
 */
class ProductionSchemaValidationConfigurationTest {

    @Test
    void productionProfileValidatesSchemaWithoutChangingIt() throws IOException {
        PropertySource<?> properties = loadProductionProperties();

        assertThat(properties.getProperty("spring.jpa.hibernate.ddl-auto"))
                .isEqualTo("validate");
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
