package com.recommendfood.backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.modulith.Modulith;

@Modulith
@SpringBootApplication
public class RecommendFoodBackendApplication {

    public static void main(String[] args) {
        SpringApplication.run(RecommendFoodBackendApplication.class, args);
    }
}