package com.recommendfood.backend.common.version;

import java.util.regex.Pattern;

/** 공개 앱 버전의 major.minor.patch 비교. 빌드 번호와 사전 출시 접미사는 허용하지 않는다. */
public record AppVersion(int major, int minor, int patch) implements Comparable<AppVersion> {
    private static final Pattern FORMAT = Pattern.compile("(0|[1-9][0-9]{0,8})\\.(0|[1-9][0-9]{0,8})\\.(0|[1-9][0-9]{0,8})");

    /**
     * 공개 버전을 검증하고 숫자 단위로 변환한다.
     * @param value 각 항목이 9자리 이하인 세 부분 버전
     * @return 비교 가능한 버전
     * @throws IllegalArgumentException 잘못된 형식 또는 누락된 버전
     */
    public static AppVersion parse(String value) {
        if (value == null || !FORMAT.matcher(value).matches()) {
            throw new IllegalArgumentException("App version must use major.minor.patch.");
        }
        String[] parts = value.split("\\.");
        return new AppVersion(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
    }

    @Override
    public int compareTo(AppVersion other) {
        int result = Integer.compare(major, other.major);
        if (result == 0) result = Integer.compare(minor, other.minor);
        if (result == 0) result = Integer.compare(patch, other.patch);
        return result;
    }
}
