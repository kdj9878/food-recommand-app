package com.recommendfood.backend.member;

import java.util.UUID;

/**
 * 회원이 탈퇴 처리될 때 연관 데이터를 정리하도록 발행하는 애플리케이션 이벤트입니다.
 *
 * <p>회원 모듈이 탈퇴 상태 변경과 Refresh Token 폐기를 수행한 뒤 발행하며,
 * 좋아요 및 검색 이력 모듈은 이 이벤트를 받아 해당 회원의 소유 데이터를 삭제합니다.
 * 이벤트 리스너의 실행 단계와 트랜잭션 경계는 각 소비 모듈이 정의합니다.</p>
 *
 * @param memberId 탈퇴 처리된 회원 식별자
 */
public record MemberDeletedEvent(UUID memberId) {
}
