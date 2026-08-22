package com.recommendfood.backend.member.internal.records;

/**
 * Refresh Token 세션을 발급한 클라이언트 기기의 식별 정보입니다.
 *
 * <p>기기별 로그인 세션을 구분하고 rotation 시 원래 세션 정보를 승계하는 데 사용합니다.</p>
 *
 * @param deviceId 앱이 생성해 Secure Storage에 보관하는 기기 식별자
 * @param platform 클라이언트 플랫폼 식별값
 */
public record DeviceSessionInfo(String deviceId, String platform) {}
