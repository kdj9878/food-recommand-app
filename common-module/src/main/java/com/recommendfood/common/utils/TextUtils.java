package com.recommendfood.common.utils;

/**
 * 텍스트와 관련된 유틸리티 메서드를 제공하는 클래스.
 * 이 클래스는 정적 메서드만 포함되며, 인스턴스화를 방지하기 위해 private 생성자를 가진다.
 */
public final class TextUtils {

    private TextUtils() {
    }

    /**
     * 주어진 문자열이 {@code null}, 빈 문자열 또는 공백으로만 구성되어 있는지 확인한다.
     *
     * @param value 확인할 문자열
     * @return 문자열에 유효한 문자가 없으면 {@code true}
     */
    public static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    /**
     * 주어진 텍스트 값이 null이 아니며 비어있지 않은지 확인하고,
     * 유효한 경우 공백을 제거한 상태로 반환하는 메서드.
     *
     * @param value 입력받은 텍스트 값
     * @param fieldName 유효성 검증에서 사용할 필드 이름
     * @return 공백이 제거된 유효한 텍스트 값
     * @throws IllegalArgumentException 텍스트 값이 null이거나 비어 있는 경우
     */
    public static String requireText(String value, String fieldName) {
        if (isBlank(value)) {
            throw new IllegalArgumentException(fieldName + " must not be blank");
        }
        return value.trim();
    }
}
