package com.recommendfood.backend.searchhistory.internal.infrastructure;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import com.recommendfood.backend.searchhistory.internal.application.FoodSearchDuplicateCache;
import com.recommendfood.backend.searchhistory.internal.application.FoodSearchDuplicateReservation;

/**
 * Redis Lua script로 검색 중복 키의 예약, 확정 및 해제를 원자적으로 처리한다.
 */
@Component
public class RedisFoodSearchDuplicateCache implements FoodSearchDuplicateCache {

    private static final String KEY_PREFIX = "food-search:dedupe:";
    private static final String PENDING = "P";
    private static final String COMMITTED = "C";
    private static final String SEPARATOR = "|";

    private static final DefaultRedisScript<String> RESERVE_SCRIPT = new DefaultRedisScript<>("""
            local existing = redis.call('GET', KEYS[1])
            if existing then
                return existing
            end
            redis.call('SET', KEYS[1], ARGV[1], 'PX', ARGV[2])
            return ARGV[1]
            """, String.class);

    private static final DefaultRedisScript<Long> COMMIT_SCRIPT = new DefaultRedisScript<>("""
            if redis.call('GET', KEYS[1]) == ARGV[1] then
                redis.call('SET', KEYS[1], ARGV[2], 'PX', ARGV[3])
                return 1
            end
            return 0
            """, Long.class);

    private static final DefaultRedisScript<Long> RELEASE_SCRIPT = new DefaultRedisScript<>("""
            if redis.call('GET', KEYS[1]) == ARGV[1] then
                return redis.call('DEL', KEYS[1])
            end
            return 0
            """, Long.class);

    private final StringRedisTemplate redisTemplate;

    /**
     * Redis 기반 검색 중복 캐시를 생성한다.
     *
     * @param redisTemplate 문자열 키와 예약 값을 저장하고 Lua script를 실행할 Redis template
     */
    public RedisFoodSearchDuplicateCache(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    /**
     * {@inheritDoc}
     *
     * <p>Lua script 한 번으로 기존 값 조회와 신규 pending 토큰 저장을 처리한다.</p>
     */
    @Override
    public FoodSearchDuplicateReservation reserve(
            UUID memberId,
            String conditionFingerprint,
            UUID candidateSessionId,
            Instant searchedAt,
            Duration ttl
    ) {
        String pendingToken = token(PENDING, candidateSessionId, searchedAt);
        String storedToken = redisTemplate.execute(
                RESERVE_SCRIPT,
                List.of(key(memberId, conditionFingerprint)),
                pendingToken,
                Long.toString(ttl.toMillis())
        );
        ParsedToken parsed = parse(storedToken);
        return new FoodSearchDuplicateReservation(
                parsed.sessionId(),
                parsed.searchedAt(),
                storedToken,
                pendingToken.equals(storedToken)
        );
    }

    /**
     * {@inheritDoc}
     *
     * <p>현재 Redis 값이 예약 토큰과 일치할 때만 committed 토큰으로 교체한다.</p>
     */
    @Override
    public void commit(
            UUID memberId,
            String conditionFingerprint,
            FoodSearchDuplicateReservation reservation,
            Duration ttl
    ) {
        redisTemplate.execute(
                COMMIT_SCRIPT,
                List.of(key(memberId, conditionFingerprint)),
                reservation.token(),
                token(COMMITTED, reservation.sessionId(), reservation.searchedAt()),
                Long.toString(ttl.toMillis())
        );
    }

    /**
     * {@inheritDoc}
     *
     * <p>현재 Redis 값이 예약 토큰과 일치할 때만 키를 삭제한다.</p>
     */
    @Override
    public void release(
            UUID memberId,
            String conditionFingerprint,
            FoodSearchDuplicateReservation reservation
    ) {
        redisTemplate.execute(
                RELEASE_SCRIPT,
                List.of(key(memberId, conditionFingerprint)),
                reservation.token()
        );
    }

    @Override
    public void evictMember(UUID memberId) {
        try (Cursor<String> keys = redisTemplate.scan(
                ScanOptions.scanOptions()
                        .match(KEY_PREFIX + memberId + ":*")
                        .count(100)
                        .build()
        )) {
            keys.forEachRemaining(redisTemplate::delete);
        }
    }

    /**
     * 회원과 검색 조건 지문으로 Redis 중복 키를 생성한다.
     *
     * @param memberId 검색을 확정한 회원 식별자
     * @param conditionFingerprint 정규화된 검색 조건 지문
     * @return 검색 중복 판정용 Redis 키
     */
    private String key(UUID memberId, String conditionFingerprint) {
        return KEY_PREFIX + memberId + ":" + conditionFingerprint;
    }

    /**
     * 예약 상태와 검색 세션 정보를 Redis 저장 문자열로 직렬화한다.
     *
     * @param state pending 또는 committed 상태 코드
     * @param sessionId 검색 세션 식별자
     * @param searchedAt 최초 검색 시각
     * @return 구분자로 연결한 Redis 저장값
     */
    private String token(String state, UUID sessionId, Instant searchedAt) {
        return state + SEPARATOR + sessionId + SEPARATOR + searchedAt.toEpochMilli();
    }

    /**
     * Redis 저장 문자열에서 검색 세션 식별자와 최초 검색 시각을 복원한다.
     *
     * @param value Redis에서 조회한 예약 문자열
     * @return 파싱된 검색 세션 정보
     * @throws IllegalStateException 상태, UUID 또는 epoch millisecond 형식이 올바르지 않은 경우
     */
    private ParsedToken parse(String value) {
        String[] parts = value.split("\\|", -1);
        if (parts.length != 3 || !(PENDING.equals(parts[0]) || COMMITTED.equals(parts[0]))) {
            throw new IllegalStateException("Redis 검색 중복 예약 값이 올바르지 않습니다.");
        }
        try {
            return new ParsedToken(
                    UUID.fromString(parts[1]),
                    Instant.ofEpochMilli(Long.parseLong(parts[2]))
            );
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException("Redis 검색 중복 예약 값이 올바르지 않습니다.", exception);
        }
    }

    /**
     * Redis 예약 문자열에서 복원한 검색 세션 정보이다.
     *
     * @param sessionId 검색 세션 식별자
     * @param searchedAt 최초 검색 시각
     */
    private record ParsedToken(UUID sessionId, Instant searchedAt) {
    }
}
