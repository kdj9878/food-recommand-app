# 회원 탈퇴

```http
DELETE /api/me
Authorization: Bearer {accessToken}
```

회원을 탈퇴 상태로 변경하고 개인정보 동의 결정 이력과 이력 활용 현재 상태를 삭제한 뒤
모든 리프레시 토큰을 폐기한다. `MemberDeletedEvent`를 통해 다른 모듈의 좋아요, 검색 이력과
개인화 데이터 정리를 요청한다. 연관 데이터 정리에 실패하면 탈퇴 트랜잭션도 롤백된다.

Apple 회원은 저장된 refresh token 암호문을 같은 트랜잭션에서 철회 outbox로 옮긴다. 응답 후
Batch의 `appleTokenRevocationJob`이 Apple token 철회 API를 호출하며, 일시 장애에는 제한된
지수 backoff로 재시도한다.
따라서 Apple API 장애는 이미 생성된 철회 작업이나 회원 탈퇴 응답을 취소하지 않는다. 철회가
성공하면 outbox의 암호문을 삭제하고, 최대 시도 횟수를 소진한 작업은 운영 조사 대상으로 남긴다.

## 성공 응답

`204 No Content`

## 실패 응답

| 상태 | 발생 조건 | `message` |
| --- | --- | --- |
| `400 Bad Request` | 활성 회원 프로필을 찾을 수 없음 | `회원 정보를 찾을 수 없습니다.` |
| `401 Unauthorized` | 전달한 Authorization 값 또는 액세스 토큰이 유효하지 않음 | 인증 오류 메시지 |
| `500 Internal Server Error` | 탈퇴 또는 연관 데이터 정리 중 처리되지 않은 오류 | `Internal server error.` |
