package com.recommendfood.backend.common;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 인증과 관련된 설정값을 바인딩하기 위한 클래스.
 * <p>
 * Spring Boot의 {@code @ConfigurationProperties}를 사용하여
 * {@code app.auth} 프리픽스를 가지는 설정값들을 매핑함.
 * </p>
 *
 * @see ConfigurationProperties
 */
@ConfigurationProperties(prefix = "app.auth")
public record AuthProperties(
        String jwtSecret,
        Duration accessTokenExpireTime,
        Duration refreshTokenExpireTime
) {}
