package com.recommendfood.backend.member.internal.domain;

/**
 * 회원에게 고지하거나 명시적 결정을 받는 문서 유형이다.
 *
 * <p>이 유형은 화면과 저장 모델을 구분하기 위한 값이며, 각 개인정보 처리의 법적 근거가
 * 반드시 동의임을 의미하지 않는다.</p>
 */
public enum ConsentType {

    /** 서비스 이용약관 */
    SERVICE_TERMS,

    /** 계정·서비스 제공을 위한 개인정보 처리 안내 또는 동의 */
    PRIVACY_PROCESSING,

    /** 검색·행동 이력의 개인화 추천 활용 동의 */
    HISTORY_USAGE,

    /** 맞춤형 광고와 광고 식별자 활용 동의 */
    PERSONALIZED_ADS,

    /** Google 계정 성별·출생연도 활용 동의 */
    GOOGLE_PROFILE,

    /** 오류·진단 데이터 처리 동의 */
    CRASH_DIAGNOSTICS
}
