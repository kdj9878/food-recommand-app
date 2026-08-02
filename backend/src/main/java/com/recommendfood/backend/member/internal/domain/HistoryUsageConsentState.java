package com.recommendfood.backend.member.internal.domain;

/**
 * 회원의 현재 검색·행동 이력 활용 동의 상태
 */
public enum HistoryUsageConsentState {
    /**
     * 이력 활용에 동의한 상태
     */
    CONSENTED,

    /**
     * 기존 동의를 철회한 상태
     */
    WITHDRAWN
}
