package com.recommendfood.batch.config;

import java.time.Duration;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.recommendfood.batch.service.FoodImageAvailability;
import com.recommendfood.batch.service.LocalFoodImageAvailability;
import com.recommendfood.batch.service.S3FoodImageAvailability;

import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.retries.StandardRetryStrategy;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;

/** 저장소 모드별 이미지 존재 검사와 S3 연결 수명·재시도 정책 구성. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({FoodImageStorageProperties.class, MukbangCollectionProperties.class})
public class FoodImageStorageConfig {

    @Bean
    @ConditionalOnProperty(name = "food.images.type", havingValue = "local", matchIfMissing = true)
    FoodImageAvailability localFoodImageAvailability(MukbangCollectionProperties properties) {
        return new LocalFoodImageAvailability(properties.foodImageDirectory());
    }

    @Bean(destroyMethod = "close")
    @ConditionalOnProperty(name = "food.images.type", havingValue = "s3")
    S3Client foodImageS3Client(FoodImageStorageProperties properties) {
        return clientBuilder(properties).build();
    }

    static S3ClientBuilder clientBuilder(FoodImageStorageProperties properties) {
        return S3Client.builder()
                .region(Region.of(properties.region()))
                .httpClientBuilder(UrlConnectionHttpClient.builder()
                        .connectionTimeout(Duration.ofSeconds(2)).socketTimeout(Duration.ofSeconds(5)))
                .overrideConfiguration(configuration -> configuration
                        .apiCallAttemptTimeout(Duration.ofSeconds(5))
                        .apiCallTimeout(Duration.ofSeconds(20))
                        .retryStrategy(StandardRetryStrategy.builder().maxAttempts(3).build()));
    }

    @Bean
    @ConditionalOnProperty(name = "food.images.type", havingValue = "s3")
    FoodImageAvailability s3FoodImageAvailability(S3Client client, FoodImageStorageProperties properties) {
        return new S3FoodImageAvailability(client, properties.bucket());
    }
}
