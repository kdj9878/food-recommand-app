package com.recommendfood.batch;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableScheduling
@EntityScan(basePackages = {
        "com.recommendfood.batch",
        "com.recommendfood.common.domain"
})
@SpringBootApplication
public class RecommendFoodBatchApplication {

    public static void main(String[] args) {
        SpringApplication.run(RecommendFoodBatchApplication.class, args);
    }
}
