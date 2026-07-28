package com.recommendfood.batch.infrastructure;

import static org.mockito.Mockito.verify;

import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;

@ExtendWith(MockitoExtension.class)
class RedisFoodSearchPreferenceCacheInvalidatorTest {

    private static final UUID MEMBER_ID =
            UUID.fromString("11111111-1111-1111-1111-111111111111");

    @Mock
    StringRedisTemplate redisTemplate;

    @DisplayName("API와 공유하는 회원·정책 버전 Redis 키를 삭제한다")
    @Test
    void deletesPreferenceCacheKey() {
        new RedisFoodSearchPreferenceCacheInvalidator(redisTemplate)
                .invalidate(MEMBER_ID, "v1");

        verify(redisTemplate).delete(
                "food-search:preference:" + MEMBER_ID + ":v1"
        );
    }
}
