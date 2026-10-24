package com.recommendfood.backend.common;

import java.net.URI;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * DB의 이미지 경로를 환경별 이미지 제공 origin과 결합하는 공개 공통 API.
 * DB 값을 변경하거나 이미지 서버에 요청하지 않는다.
 */
@Component
public class FoodImageUrlResolver {

    private final String baseUrl;
    private static final Pattern FOOD_PNG = Pattern.compile("/?assets/images/foods/([a-z0-9]+(?:-[a-z0-9]+)*)\\.png");

    /**
     * 이미지 origin 설정을 검증하고 끝의 슬래시를 정규화한다.
     *
     * @param baseUrl 필수 이미지 주소, 경로·인증정보·쿼리·fragment 없는 HTTPS origin
     * @throws IllegalArgumentException 설정이 없거나 HTTPS origin 형식이 아닌 경우
     */
    public FoodImageUrlResolver(@Value("${app.assets.food-images-base-url:}") String baseUrl) {
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new IllegalArgumentException("FOOD_IMAGES_BASE_URL은 필수 설정입니다.");
        }
        String normalized = baseUrl.strip().replaceAll("/+$", "");
        URI origin = URI.create(normalized);
        if (!"https".equalsIgnoreCase(origin.getScheme()) || origin.getHost() == null
                || origin.getRawUserInfo() != null || !origin.getRawPath().isEmpty()
                || origin.getRawQuery() != null || origin.getRawFragment() != null
                || origin.getPort() == 0 || origin.getPort() > 65535) {
            throw new IllegalArgumentException("FOOD_IMAGES_BASE_URL은 HTTPS origin이어야 합니다.");
        }
        this.baseUrl = normalized;
    }

    /**
     * 기존 HTTP(S) 절대 URL은 보존하고 상대 경로에 설정된 origin을 결합한다.
     * 표준 음식 PNG 상대 경로는 항상 WebP 파생본 경로로 변환하며 DB 값은 보존한다.
     *
     * @param imageUrl DB에 저장된 이미지 상대 경로 또는 HTTP(S) 절대 URL
     * @return 기존 절대 URL이면 원래 값, 그 외에는 이미지 origin 기준 절대 URL
     * @throws IllegalArgumentException 이미지 값이 비었거나 지원하지 않는 URI 형식인 경우
     */
    public String resolve(String imageUrl) {
        if (imageUrl == null || imageUrl.isBlank()) {
            throw new IllegalArgumentException("음식 이미지 경로는 비어 있을 수 없습니다.");
        }
        URI image = URI.create(imageUrl);
        if (image.isAbsolute()) {
            // 기존 외부 이미지 URL의 도메인과 쿼리 보존
            if (("http".equalsIgnoreCase(image.getScheme()) || "https".equalsIgnoreCase(image.getScheme()))
                    && image.getHost() != null) {
                return imageUrl;
            }
            throw new IllegalArgumentException("음식 이미지 절대 URL은 HTTP(S) 형식이어야 합니다.");
        }
        if (image.getRawAuthority() != null) {
            throw new IllegalArgumentException("음식 이미지 경로에 외부 호스트를 지정할 수 없습니다.");
        }
        var foodPng = FOOD_PNG.matcher(image.getRawPath());
        if (foodPng.matches()) {
            // PNG는 로컬 원본의 식별 경로이며 S3의 게시 대상은 WebP만 허용
            return baseUrl + "/assets/images/foods/webp-v1/" + foodPng.group(1) + ".webp"
                    + (image.getRawQuery() == null ? "" : "?" + image.getRawQuery())
                    + (image.getRawFragment() == null ? "" : "#" + image.getRawFragment());
        }
        return baseUrl + (imageUrl.startsWith("/") ? imageUrl : "/" + imageUrl);
    }
}
