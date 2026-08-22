package com.recommendfood.backend.member.internal.domain;

/**
 * Refresh Token이 더 이상 사용될 수 없게 된 최초 사유입니다.
 */
public enum RefreshTokenRevocationReason {
    /** 정상적인 rotation으로 새 토큰이 발급되어 기존 토큰이 교체됨. */
    ROTATED,
    /** 사용자가 현재 세션에서 로그아웃함. */
    LOGOUT,
    /** 회원 탈퇴로 회원의 모든 세션이 종료됨. */
    ACCOUNT_DELETED,
    /** 보안 정책 또는 관리자 조치로 회원의 모든 세션이 초기화됨. */
    SECURITY_RESET,
    /** 교체된 토큰의 재사용이 감지되어 해당 토큰 패밀리가 폐기됨. */
    REUSE_DETECTED
}
