package com.recommendfood.batch.infrastructure;

import java.util.UUID;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import com.recommendfood.batch.service.FoodSearchPreferenceCacheInvalidator;
import com.recommendfood.common.searchhistory.FoodSearchPreferenceCacheKey;

/**
 * Redis에서 회원과 정책 버전별 검색 선호도 캐시를 제거한다.
 */
@Component
public class RedisFoodSearchPreferenceCacheInvalidator
        implements FoodSearchPreferenceCacheInvalidator {

    private final StringRedisTemplate redisTemplate;

    /**
     * Redis 검색 선호도 캐시 무효화 컴포넌트를 생성한다.
     *
     * @param redisTemplate 문자열 Redis 연산 template
     */
    public RedisFoodSearchPreferenceCacheInvalidator(
            StringRedisTemplate redisTemplate
    ) {
        this.redisTemplate = redisTemplate;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void invalidate(UUID memberId, String policyVersion) {
        redisTemplate.delete(
                FoodSearchPreferenceCacheKey.of(memberId, policyVersion)
        );
    }
}
