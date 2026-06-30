package com.recommendfood.backend.member.internal.application;

public record SsoAccount(String externalId, String email, String ssoDisplayName) {
}
