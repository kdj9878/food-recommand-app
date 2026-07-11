package com.recommendfood.backend.member.internal.domain;

public enum RefreshTokenRevocationReason {
    ROTATED,
    LOGOUT,
    ACCOUNT_DELETED,
    SECURITY_RESET,
    REUSE_DETECTED
}
