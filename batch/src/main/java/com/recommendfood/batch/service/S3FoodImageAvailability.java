package com.recommendfood.batch.service;

import static com.recommendfood.common.utils.TextUtils.imageSlug;

import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;

/** 비공개 S3의 PNG 객체를 HeadObject로 확인하며 이미지 본문은 다운로드하지 않는 저장소. */
public class S3FoodImageAvailability implements FoodImageAvailability {

    private final S3Client client;
    private final String bucket;

    /**
     * @param client 기본 자격 증명 체인과 제한된 재시도가 구성된 S3 클라이언트
     * @param bucket 이미지 전용 버킷
     */
    public S3FoodImageAvailability(S3Client client, String bucket) {
        this.client = client;
        this.bucket = bucket;
    }

    @Override
    public boolean exists(String englishName) {
        String key = "assets/images/foods/webp-v1/" + imageSlug(englishName) + ".webp";
        try {
            client.headObject(HeadObjectRequest.builder().bucket(bucket).key(key).build());
            return true;
        } catch (S3Exception exception) {
            if (exception.statusCode() == 404) {
                // 403은 누락이 아닌 접근 권한 오류
                return false;
            }
            throw new IllegalStateException("S3 음식 이미지 확인 실패: status=" + exception.statusCode(), exception);
        } catch (SdkException exception) {
            throw new IllegalStateException("S3 음식 이미지 통신 또는 인증 실패", exception);
        }
    }
}
