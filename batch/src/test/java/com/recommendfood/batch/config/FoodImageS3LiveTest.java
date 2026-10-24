package com.recommendfood.batch.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import com.recommendfood.batch.service.S3FoodImageAvailability;

/**
 * 명시적으로 선택한 개발 버킷에서 실제 SDK 인증과 HEAD 계약을 검증하는 선택 실행 검사.
 * Spring 애플리케이션과 Job은 시작하지 않으며 S3 쓰기나 DB 접근은 수행하지 않는다.
 */
@EnabledIfEnvironmentVariable(named = "FOOD_IMAGE_S3_LIVE_CHECK", matches = "true")
class FoodImageS3LiveTest {

    @Test
    void existingImageIsAvailableAndMissingImageIsSkippedWithRealCredentials() {
        String bucket = System.getenv("FOOD_IMAGES_S3_BUCKET");
        String region = System.getenv("AWS_REGION");
        assertThat(bucket).as("명시적인 개발 음식 이미지 버킷만 허용")
                .matches("recommend-food-food-images-dev-[a-z0-9]{3,12}-[0-9]{12}");
        assertThat(region).as("개발 인프라의 서울 리전").isEqualTo("ap-northeast-2");

        var properties = new FoodImageStorageProperties("s3", bucket, region);
        try (var client = FoodImageStorageConfig.clientBuilder(properties).build()) {
            var availability = new S3FoodImageAvailability(client, bucket);
            assertThat(availability.exists("kimchi-jeon")).as("기존 김치전 이미지 HEAD 성공").isTrue();
            assertThat(availability.exists("food-image-live-check-missing"))
                    .as("없는 키의 404는 누락 처리, 403 등 오류는 검사 실패").isFalse();
        }
    }
}
