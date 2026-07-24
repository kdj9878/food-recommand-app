package com.recommendfood.backend.searchhistory.internal.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

import com.recommendfood.backend.searchhistory.internal.application.FoodSearchDuplicateReservation;

@ExtendWith(MockitoExtension.class)
class RedisFoodSearchDuplicateCacheTest {

    private static final UUID MEMBER_ID =
            UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID SESSION_ID =
            UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final Instant SEARCHED_AT = Instant.parse("2026-07-25T12:00:00Z");

    @Mock
    StringRedisTemplate redisTemplate;

    @SuppressWarnings({"rawtypes", "unchecked"})
    @DisplayName("후보 토큰을 Redis에 새로 저장하면 예약 소유권을 반환한다")
    @Test
    void reservesNewSearch() {
        String token = "P|" + SESSION_ID + "|" + SEARCHED_AT.toEpochMilli();
        given(redisTemplate.execute(
                any(RedisScript.class),
                anyList(),
                any(Object[].class)
        )).willReturn(token);
        RedisFoodSearchDuplicateCache cache = new RedisFoodSearchDuplicateCache(redisTemplate);

        FoodSearchDuplicateReservation reservation = cache.reserve(
                MEMBER_ID,
                "fingerprint",
                SESSION_ID,
                SEARCHED_AT,
                Duration.ofMinutes(5)
        );

        assertThat(reservation.sessionId()).isEqualTo(SESSION_ID);
        assertThat(reservation.searchedAt()).isEqualTo(SEARCHED_AT);
        assertThat(reservation.owner()).isTrue();
        assertThat(reservation.token()).isEqualTo(token);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    @DisplayName("Redis에 기존 토큰이 있으면 기존 세션과 비소유 예약을 반환한다")
    @Test
    void returnsExistingSearch() {
        UUID existingId = UUID.fromString("33333333-3333-3333-3333-333333333333");
        Instant existingAt = SEARCHED_AT.minusSeconds(30);
        String token = "C|" + existingId + "|" + existingAt.toEpochMilli();
        given(redisTemplate.execute(
                any(RedisScript.class),
                anyList(),
                any(Object[].class)
        )).willReturn(token);
        RedisFoodSearchDuplicateCache cache = new RedisFoodSearchDuplicateCache(redisTemplate);

        FoodSearchDuplicateReservation reservation = cache.reserve(
                MEMBER_ID,
                "fingerprint",
                SESSION_ID,
                SEARCHED_AT,
                Duration.ofMinutes(5)
        );

        assertThat(reservation.sessionId()).isEqualTo(existingId);
        assertThat(reservation.searchedAt()).isEqualTo(existingAt);
        assertThat(reservation.owner()).isFalse();
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    @DisplayName("Redis 예약 값의 형식이 잘못되면 예외를 발생시킨다")
    @Test
    void rejectsMalformedReservation() {
        given(redisTemplate.execute(
                any(RedisScript.class),
                anyList(),
                any(Object[].class)
        )).willReturn("invalid");
        RedisFoodSearchDuplicateCache cache = new RedisFoodSearchDuplicateCache(redisTemplate);

        assertThatThrownBy(() -> cache.reserve(
                MEMBER_ID,
                "fingerprint",
                SESSION_ID,
                SEARCHED_AT,
                Duration.ofMinutes(5)
        ))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Redis 검색 중복 예약 값이 올바르지 않습니다.");
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    @DisplayName("DB 트랜잭션 결과에 따라 예약을 확정하고 해제한다")
    @Test
    void commitsAndReleasesReservation() {
        given(redisTemplate.execute(
                any(RedisScript.class),
                anyList(),
                any(Object[].class)
        )).willReturn(1L);
        RedisFoodSearchDuplicateCache cache = new RedisFoodSearchDuplicateCache(redisTemplate);
        FoodSearchDuplicateReservation reservation = new FoodSearchDuplicateReservation(
                SESSION_ID,
                SEARCHED_AT,
                "P|" + SESSION_ID + "|" + SEARCHED_AT.toEpochMilli(),
                true
        );

        cache.commit(
                MEMBER_ID,
                "fingerprint",
                reservation,
                Duration.ofMinutes(5)
        );
        cache.release(MEMBER_ID, "fingerprint", reservation);

        verify(redisTemplate, times(2)).execute(
                any(RedisScript.class),
                anyList(),
                any(Object[].class)
        );
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    @DisplayName("Redis 예약 값의 세션 ID나 시각이 올바르지 않으면 예외를 발생시킨다")
    @Test
    void rejectsMalformedReservationComponents() {
        given(redisTemplate.execute(
                any(RedisScript.class),
                anyList(),
                any(Object[].class)
        )).willReturn("P|not-a-uuid|not-a-time");
        RedisFoodSearchDuplicateCache cache = new RedisFoodSearchDuplicateCache(redisTemplate);

        assertThatThrownBy(() -> cache.reserve(
                MEMBER_ID,
                "fingerprint",
                SESSION_ID,
                SEARCHED_AT,
                Duration.ofMinutes(5)
        ))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Redis 검색 중복 예약 값이 올바르지 않습니다.")
                .hasCauseInstanceOf(IllegalArgumentException.class);
    }
}
