package com.recommendfood.backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.modulith.Modulith;

@Modulith
@EntityScan(basePackages = {
        "com.recommendfood.backend",
        "com.recommendfood.common.domain"
})
@SpringBootApplication
@ConfigurationPropertiesScan
public class RecommendFoodBackendApplication {

    public static void main(String[] args) {
        SpringApplication.run(RecommendFoodBackendApplication.class, args);
    }
}
