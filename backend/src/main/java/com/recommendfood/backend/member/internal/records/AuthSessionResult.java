package com.recommendfood.backend.member.internal.records;

import com.recommendfood.backend.member.internal.domain.MemberProfile;

public record AuthSessionResult(MemberProfile member, AuthTokenPair tokens) {}
