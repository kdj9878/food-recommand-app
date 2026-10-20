package com.recommendfood.backend.member.internal.domain;

/** Apple refresh token 철회 작업 상태. */
public enum AppleTokenRevocationStatus {
    /** 다음 실행 시각 이후 재시도 가능한 상태 */
    PENDING,
    /** 최대 시도 횟수를 소진해 운영 조치가 필요한 상태 */
    EXHAUSTED
}
