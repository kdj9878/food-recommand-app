package com.recommendfood.backend.member.internal.records;

/**
 * 검증이 완료된 SSO ID Token에서 추출한 계정 식별 정보입니다.
 *
 * <p>인증 처리 중 회원을 조회하거나 생성하기 위한 단기 전송 객체이며 원본 ID Token을
 * 포함하거나 영속화하지 않습니다. 표시 이름은 SSO 제공자가 전달하지 않을 수 있습니다.</p>
 *
 * @param externalId SSO 제공자 내부에서 계정을 유일하게 식별하는 subject
 * @param email SSO 제공자가 검증된 토큰에 포함한 이메일
 * @param ssoDisplayName SSO 제공자가 전달한 원본 표시 이름, 없으면 {@code null}
 */
public record SsoAccount(String externalId, String email, String ssoDisplayName) {
}
