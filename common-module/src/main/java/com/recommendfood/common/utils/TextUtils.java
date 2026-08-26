package com.recommendfood.common.utils;

import java.util.Locale;

/**
 * 문자열 확인과 검증에 사용하는 정적 유틸리티 클래스.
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
     * 텍스트가 {@code null} 또는 공백 문자열이 아닌지 검증하고 앞뒤 공백을 제거한다.
     *
     * @param value 입력받은 텍스트 값
     * @param fieldName 유효성 검증에서 사용할 필드 이름
     * @return 앞뒤 공백이 제거된 텍스트
     * @throws IllegalArgumentException 값이 {@code null}이거나 공백 문자열인 경우
     */
    public static String requireText(String value, String fieldName) {
        if (isBlank(value)) {
            throw new IllegalArgumentException(fieldName + ": 값은 비어 있을 수 없습니다.");
        }
        return value.strip();
    }

    /**
     * 텍스트 길이가 지정된 최대 길이를 초과하지 않는지 검증한다.
     *
     * <p>이 메서드는 문자열을 정리하거나 필수 값을 검증하지 않는다.</p>
     *
     * @param value 검증할 텍스트
     * @param maxLength 허용할 최대 길이
     * @param fieldName 오류 메시지에 사용할 필드명
     * @return 입력받은 텍스트
     * @throws NullPointerException 값이 {@code null}인 경우
     * @throws IllegalArgumentException 최대 길이가 음수이거나 값이 최대 길이를 초과한 경우
     */
    public static String requireMaxLength(String value, int maxLength, String fieldName) {
        if (maxLength < 0) {
            throw new IllegalArgumentException("maxLength must not be negative");
        }
        if (value.length() > maxLength) {
            throw new IllegalArgumentException(
                    fieldName + ": " + maxLength + "자를 초과할 수 없습니다."
            );
        }
        return value;
    }

    /**
     * 문자열을 이미지 파일명에 사용할 영문 소문자 슬러그로 변환한다.
     *
     * <p>영문자와 숫자가 아닌 연속 문자는 대시 하나로 치환하고 문자열 양 끝의
     * 대시는 제거한다.</p>
     *
     * @param value 슬러그로 변환할 문자열
     * @return 영문 소문자, 숫자와 대시로 구성된 이미지 슬러그
     * @throws NullPointerException 값이 {@code null}인 경우
     */
    public static String imageSlug(String value) {
        return value.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("(^-+|-+$)", "");
    }
}
