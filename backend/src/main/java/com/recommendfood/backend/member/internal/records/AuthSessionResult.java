package com.recommendfood.backend.member.internal.records;

import com.recommendfood.backend.member.internal.domain.MemberProfile;

/**
 * 로그인 또는 회원가입 완료 후 생성된 인증 세션 결과입니다.
 *
 * @param member 인증된 회원 프로필
 * @param tokens 해당 회원과 기기에 새로 발급된 토큰 쌍
 */
public record AuthSessionResult(MemberProfile member, AuthTokenPair tokens) {}
