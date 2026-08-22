package com.recommendfood.backend.member.internal.application;

import com.recommendfood.backend.common.ApiAuthenticationException;

/**
 * rotation으로 이미 폐기된 Refresh Token이 다시 제출되었음을 나타내는 인증 예외입니다.
 *
 * <p>이 예외가 발생하기 전에 같은 토큰 패밀리의 세션이 모두 폐기됩니다.</p>
 */
public class RefreshTokenReuseException extends ApiAuthenticationException {

    /**
     * 클라이언트에 노출할 재사용 탐지 메시지로 예외를 생성합니다.
     */
    public RefreshTokenReuseException() {
        super("Refresh token 재사용이 감지되어 해당 기기의 세션을 폐기했습니다.");
    }
}
