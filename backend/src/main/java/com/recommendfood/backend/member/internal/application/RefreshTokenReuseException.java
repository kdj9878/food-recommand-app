package com.recommendfood.backend.member.internal.application;

import com.recommendfood.backend.common.ApiAuthenticationException;

public class RefreshTokenReuseException extends ApiAuthenticationException {
    public RefreshTokenReuseException() {
        super("Refresh token 재사용이 감지되어 해당 기기의 세션을 폐기했습니다.");
    }
}
