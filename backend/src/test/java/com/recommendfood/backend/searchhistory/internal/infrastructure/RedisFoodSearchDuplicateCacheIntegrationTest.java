package com.recommendfood.backend.searchhistory.internal.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import com.recommendfood.backend.searchhistory.internal.application.FoodSearchDuplicateReservation;

@Testcontainers(disabledWithoutDocker = true)
class RedisFoodSearchDuplicateCacheIntegrationTest {

    private static final UUID MEMBER_ID =
            UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final Instant SEARCHED_AT = Instant.parse("2026-07-25T12:00:00Z");
    private static final Duration TTL = Duration.ofMinutes(5);

    @Container
    static final GenericContainer<?> REDIS =
            new GenericContainer<>(DockerImageName.parse("redis:7.4-alpine"))
                    .withExposedPorts(6379);

    static LettuceConnectionFactory connectionFactory;
    static RedisFoodSearchDuplicateCache cache;

    @BeforeAll
    static void setUpRedis() {
        connectionFactory = new LettuceConnectionFactory(
                REDIS.getHost(),
                REDIS.getMappedPort(6379)
        );
        connectionFactory.afterPropertiesSet();
        StringRedisTemplate template = new StringRedisTemplate(connectionFactory);
        template.afterPropertiesSet();
        cache = new RedisFoodSearchDuplicateCache(template);
    }

    @AfterAll
    static void closeRedis() {
        if (connectionFactory != null) {
            connectionFactory.destroy();
        }
    }

    @DisplayName("동일 검색 조건은 원자적으로 최초 세션 ID를 반환한다")
    @Test
    void reservesSearchConditionAtomically() {
        UUID firstId = UUID.randomUUID();
        UUID secondId = UUID.randomUUID();

        FoodSearchDuplicateReservation first = cache.reserve(
                MEMBER_ID,
                "same-fingerprint",
                firstId,
                SEARCHED_AT,
                TTL
        );
        FoodSearchDuplicateReservation second = cache.reserve(
                MEMBER_ID,
                "same-fingerprint",
                secondId,
                SEARCHED_AT.plusSeconds(1),
                TTL
        );

        assertThat(first.owner()).isTrue();
        assertThat(second.owner()).isFalse();
        assertThat(second.sessionId()).isEqualTo(firstId);
        assertThat(second.searchedAt()).isEqualTo(SEARCHED_AT);
    }

    @DisplayName("소유한 예약을 해제하면 다음 요청이 새 예약을 획득한다")
    @Test
    void releasesOwnedReservation() {
        UUID firstId = UUID.randomUUID();
        FoodSearchDuplicateReservation first = cache.reserve(
                MEMBER_ID,
                "released-fingerprint",
                firstId,
                SEARCHED_AT,
                TTL
        );
        cache.release(MEMBER_ID, "released-fingerprint", first);

        UUID secondId = UUID.randomUUID();
        FoodSearchDuplicateReservation second = cache.reserve(
                MEMBER_ID,
                "released-fingerprint",
                secondId,
                SEARCHED_AT.plusSeconds(1),
                TTL
        );

        assertThat(second.owner()).isTrue();
        assertThat(second.sessionId()).isEqualTo(secondId);
    }
}
