package com.recommendfood.backend.searchhistory.internal.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.recommendfood.backend.searchhistory.internal.application.FoodSearchPreference;
import com.recommendfood.common.domain.searchhistory.FoodSearchPreferenceType;

@ExtendWith(MockitoExtension.class)
class RedisFoodSearchPreferenceCacheTest {

    private static final UUID MEMBER_ID =
            UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final String POLICY_VERSION = "v1";
    private static final Duration TTL = Duration.ofMinutes(30);

    @Mock
    StringRedisTemplate redisTemplate;

    @Mock
    ValueOperations<String, String> valueOperations;

    RedisFoodSearchPreferenceCache cache;

    @BeforeEach
    void setUp() {
        cache = new RedisFoodSearchPreferenceCache(
                redisTemplate,
                new ObjectMapper().findAndRegisterModules()
        );
    }

    @DisplayName("Redis 키가 없으면 cache miss를 반환한다")
    @Test
    void returnsEmptyWhenKeyDoesNotExist() {
        given(redisTemplate.opsForValue()).willReturn(valueOperations);
        given(valueOperations.get(key())).willReturn(null);

        assertThat(cache.find(MEMBER_ID, POLICY_VERSION)).isEmpty();
    }

    @DisplayName("검색 선호도 목록을 JSON으로 저장하고 복원한다")
    @Test
    void storesAndReadsPreferences() {
        given(redisTemplate.opsForValue()).willReturn(valueOperations);
        List<FoodSearchPreference> preferences = List.of(preference());
        cache.put(MEMBER_ID, POLICY_VERSION, preferences, TTL);
        ArgumentCaptor<String> valueCaptor = ArgumentCaptor.forClass(String.class);
        verify(valueOperations).set(
                eq(key()),
                valueCaptor.capture(),
                eq(TTL)
        );

        given(valueOperations.get(key())).willReturn(valueCaptor.getValue());

        assertThat(cache.find(MEMBER_ID, POLICY_VERSION))
                .contains(preferences);
    }

    @DisplayName("손상된 Redis 값은 역직렬화 예외로 변환한다")
    @Test
    void rejectsMalformedCacheValue() {
        given(redisTemplate.opsForValue()).willReturn(valueOperations);
        given(valueOperations.get(key())).willReturn("{invalid");

        assertThatThrownBy(() -> cache.find(MEMBER_ID, POLICY_VERSION))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Redis 검색 선호도 값을 역직렬화할 수 없습니다.");
    }

    @DisplayName("검색 선호도 JSON 직렬화 실패를 캐시 예외로 변환한다")
    @Test
    void convertsSerializationFailureToCacheException() throws JsonProcessingException {
        ObjectMapper failingObjectMapper = mock(ObjectMapper.class);
        given(failingObjectMapper.writeValueAsString(any()))
                .willThrow(new JsonProcessingException("serialization failed") {
                });
        var failingCache =
                new RedisFoodSearchPreferenceCache(redisTemplate, failingObjectMapper);

        assertThatThrownBy(() ->
                failingCache.put(MEMBER_ID, POLICY_VERSION, List.of(preference()), TTL))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("검색 선호도 값을 Redis 형식으로 직렬화할 수 없습니다.")
                .hasCauseInstanceOf(JsonProcessingException.class);
    }

    private FoodSearchPreference preference() {
        return new FoodSearchPreference(
                FoodSearchPreferenceType.CUISINE_TYPE,
                "JP",
                new BigDecimal("4.50000000"),
                Instant.parse("2026-07-25T12:00:00Z")
        );
    }

    private String key() {
        return "food-search:preference:" + MEMBER_ID + ":" + POLICY_VERSION;
    }
}
