package com.recommendfood.backend.searchhistory.internal.infrastructure;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.Cursor;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.recommendfood.backend.searchhistory.internal.application.FoodSearchPreference;
import com.recommendfood.backend.searchhistory.internal.application.FoodSearchPreferenceCache;
import com.recommendfood.common.searchhistory.FoodSearchPreferenceCacheKey;

/**
 * JSON 형식으로 회원별 검색 선호도 집계 결과를 저장하는 Redis 캐시이다.
 */
@Component
public class RedisFoodSearchPreferenceCache implements FoodSearchPreferenceCache {

    /**
     * 검색 선호도 JSON 배열을 역직렬화할 때 사용하는 타입 정보이다.
     */
    private static final TypeReference<List<FoodSearchPreference>> PREFERENCE_LIST_TYPE =
            new TypeReference<>() {
            };

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    /**
     * Redis 검색 선호도 캐시를 생성한다.
     *
     * @param redisTemplate 문자열 기반 Redis template
     * @param objectMapper 검색 선호도 JSON 직렬화 도구
     */
    public RedisFoodSearchPreferenceCache(
            StringRedisTemplate redisTemplate,
            ObjectMapper objectMapper
    ) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Optional<List<FoodSearchPreference>> find(UUID memberId, String policyVersion) {
        String value = redisTemplate.opsForValue().get(
                FoodSearchPreferenceCacheKey.of(memberId, policyVersion)
        );
        if (value == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(List.copyOf(objectMapper.readValue(value, PREFERENCE_LIST_TYPE)));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Redis 검색 선호도 값을 역직렬화할 수 없습니다.", exception);
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void put(
            UUID memberId,
            String policyVersion,
            List<FoodSearchPreference> preferences,
            Duration ttl
    ) {
        try {
            String value = objectMapper.writeValueAsString(preferences);
            redisTemplate.opsForValue().set(
                    FoodSearchPreferenceCacheKey.of(memberId, policyVersion),
                    value,
                    ttl
            );
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("검색 선호도 값을 Redis 형식으로 직렬화할 수 없습니다.", exception);
        }
    }

    @Override
    public void evictMember(UUID memberId) {
        deleteMatching(FoodSearchPreferenceCacheKey.memberPattern(memberId));
    }

    private void deleteMatching(String pattern) {
        try (Cursor<String> keys = redisTemplate.scan(
                ScanOptions.scanOptions().match(pattern).count(100).build()
        )) {
            keys.forEachRemaining(redisTemplate::delete);
        }
    }
}
