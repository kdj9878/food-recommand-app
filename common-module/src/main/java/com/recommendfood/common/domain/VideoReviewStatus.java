package com.recommendfood.common.domain;

/** 서비스 운영자가 결정하는 영상 노출 검수 상태. 수집 과정에서 자동 승인하지 않는다. */
public enum VideoReviewStatus {
    PENDING, APPROVED, BLOCKED
}
