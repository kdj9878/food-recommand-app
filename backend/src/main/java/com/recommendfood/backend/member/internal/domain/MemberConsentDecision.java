package com.recommendfood.backend.member.internal.domain;

/**
 * 회원이 특정 버전의 문서에 대해 명시한 결정이다.
 *
 * <p>최초 거부와 기존 동의 철회는 모두 {@link #DECLINED}로 기록하며, 앞선 결정 이력의
 * 존재 여부로 두 상황을 구분한다.</p>
 */
public enum MemberConsentDecision {

    /** 약관·선택 문서에 동의하거나 필수 고지 문서를 확인함 */
    AGREED,

    /** 문서 내용에 동의하지 않거나 기존 동의를 철회함 */
    DECLINED
}
