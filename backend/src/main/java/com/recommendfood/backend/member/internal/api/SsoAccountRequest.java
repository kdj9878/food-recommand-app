package com.recommendfood.backend.member.internal.api;

import com.recommendfood.backend.member.internal.application.SsoAccount;

interface SsoAccountRequest {

    String externalId();

    String email();

    String displayName();

    String idToken();

    default SsoAccount toSsoAccount() {
        return new SsoAccount(externalId(), email(), displayName());
    }
}
