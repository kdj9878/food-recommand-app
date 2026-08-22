package com.recommendfood.common.utils;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Collection;

/**
 * 숫자, 기간 및 컬렉션의 범용 유효성 검증을 제공하는 정적 유틸리티 클래스.
 */
public final class ValidationUtils {

    private ValidationUtils() {
    }

    /**
     * {@link BigDecimal} 값이 {@code null}이 아니고 0보다 큰지 검증한다.
     *
     * @param value 검증할 값
     * @param fieldName 오류 메시지에 사용할 필드명
     * @return 입력받은 값
     * @throws IllegalArgumentException 값이 {@code null}이거나 0 이하인 경우
     */
    public static BigDecimal requirePositive(BigDecimal value, String fieldName) {
        if (value == null || value.signum() <= 0) {
            throw new IllegalArgumentException(fieldName + ": 값은 0보다 커야 합니다.");
        }
        return value;
    }

    /**
     * {@link BigDecimal} 값이 {@code null}이 아니고 0 이상인지 검증한다.
     *
     * @param value 검증할 값
     * @param fieldName 오류 메시지에 사용할 필드명
     * @return 입력받은 값
     * @throws IllegalArgumentException 값이 {@code null}이거나 음수인 경우
     */
    public static BigDecimal requireNonNegative(
            BigDecimal value,
            String fieldName
    ) {
        if (value == null || value.signum() < 0) {
            throw new IllegalArgumentException(fieldName + ": 값은 0 이상이어야 합니다.");
        }
        return value;
    }

    /**
     * 기간이 {@code null}이 아니고 0보다 긴지 검증한다.
     *
     * @param value 검증할 기간
     * @param fieldName 오류 메시지에 사용할 필드명
     * @return 입력받은 기간
     * @throws IllegalArgumentException 기간이 {@code null}이거나 0 이하인 경우
     */
    public static Duration requirePositive(Duration value, String fieldName) {
        if (value == null || value.isZero() || value.isNegative()) {
            throw new IllegalArgumentException(fieldName + ": 기간은 0보다 길어야 합니다.");
        }
        return value;
    }

    /**
     * 컬렉션이 {@code null}이 아니고 하나 이상의 요소를 포함하는지 검증한다.
     *
     * @param value 검증할 컬렉션
     * @param fieldName 오류 메시지에 사용할 필드명
     * @param <T> 컬렉션 타입
     * @return 입력받은 컬렉션
     * @throws IllegalArgumentException 컬렉션이 {@code null}이거나 비어 있는 경우
     */
    public static <T extends Collection<?>> T requireNotEmpty(T value, String fieldName) {
        if (value == null || value.isEmpty()) {
            throw new IllegalArgumentException(fieldName + ": 하나 이상의 항목이 필요합니다.");
        }
        return value;
    }
}
