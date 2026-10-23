package com.recommendfood.batch.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * 음식 이미지 존재 검사 저장소 설정. S3 모드의 필수 설정은 시작 시 검증한다.
 *
 * @param type local 또는 s3
 * @param bucket S3 모드의 필수 이미지 전용 버킷
 * @param region S3 모드의 필수 AWS 리전
 */
@ConfigurationProperties(prefix = "food.images")
public record FoodImageStorageProperties(@DefaultValue("local") String type, String bucket, String region) {

    public FoodImageStorageProperties {
        if (!"local".equals(type) && !"s3".equals(type)) {
            throw new IllegalArgumentException("FOOD_IMAGE_STORAGE_TYPE must be local or s3.");
        }
        if ("s3".equals(type)) {
            if (bucket == null || bucket.isBlank()) {
                throw new IllegalArgumentException("FOOD_IMAGES_S3_BUCKET is required for s3 storage.");
            }
            if (region == null || region.isBlank()) {
                throw new IllegalArgumentException("AWS_REGION is required for s3 storage.");
            }
        }
    }
}
