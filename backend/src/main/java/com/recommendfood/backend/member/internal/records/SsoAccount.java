package com.recommendfood.backend.member.internal.records;

/**
 * 검증이 완료된 SSO ID Token에서 추출한 계정 식별 정보입니다.
 *
 * <p>인증 처리 중 회원을 조회하거나 생성하기 위한 단기 전송 객체이며 원본 ID Token을
 * 포함하거나 영속화하지 않습니다.</p>
 *
 * @param externalId SSO 제공자 내부에서 계정을 유일하게 식별하는 subject
 */
public record SsoAccount(String externalId) {
}
