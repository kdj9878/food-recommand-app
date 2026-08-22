# 이력 활용 동의 변경

설정 화면에서 선택한 검색·행동 이력 활용 동의 또는 철회 상태를 반영한다.

```http
PUT /api/me/privacy/history-usage-consent
Authorization: Bearer {accessToken}
Content-Type: application/json

{
  "consented": true,
  "policyVersion": "privacy-v1"
}
```

- 동의할 때 `policyVersion`은 조회 API의 `currentPolicyVersion`과 일치해야 한다.
- 철회할 때는 `policyVersion`을 생략할 수 있다.
- 같은 정책에 대한 중복 동의는 최초 동의 시각을 유지한다.
- 중복 철회는 최초 철회 시각을 유지한다.
- 철회 이력이 없는 회원의 철회 요청도 성공한 미동의 상태를 반환한다.

## 철회 후속 처리

동의 상태를 처음 철회할 때 서버는 같은 트랜잭션에서 다음 작업을 수행한다.

1. 추천 노출·선택 원본 이벤트 삭제
2. 검색 결과 선택 원본 이벤트 삭제
3. 회원별 검색 선호도 집계 삭제
4. 확정 검색 세션 삭제
5. Redis 검색 선호도 캐시 무효화
6. Redis 확정 검색 중복 방지 캐시 무효화

DB 삭제 또는 Redis 무효화가 실패하면 철회 상태를 포함한 트랜잭션을 롤백하고 오류를
반환한다. 클라이언트는 같은 철회 요청을 재시도할 수 있으며, 삭제 작업은 이미 삭제된
행이 없어도 성공한다. 철회가 정상 완료된 뒤의 중복 요청은 이벤트를 다시 발행하지 않는다.

회원 식별자가 없는 추천 품질 집계는 철회 삭제 대상에 포함하지 않는다.

철회 성공 후 앱은 미전송 행동 이벤트 큐와 현재 추천 목록·노출 ID를 초기화한다.
수집 항목, 정책 버전 변경과 운영 점검 기준은
[이력 활용 동의와 추천 운영 정책](../../privacy/history-usage-consent-policy.md)을 따른다.

## 성공 응답

`200 OK`

응답 형식은 [이력 활용 동의 조회](get-history-usage-consent.md)와 같다.

## 실패 응답

| 상태 | 발생 조건 | `message` |
| --- | --- | --- |
| `400 Bad Request` | `consented`가 누락됨 | 입력 검증 오류 메시지 |
| `400 Bad Request` | 동의 요청의 정책 버전이 현재 정책과 다름 | `유효하지 않은 이력 활용 동의 정책 버전입니다.` |
| `400 Bad Request` | 활성 회원을 찾을 수 없음 | `회원 정보를 찾을 수 없습니다.` |
| `400 Bad Request` | 정책 버전이 50자를 초과함 | 입력 검증 오류 메시지 |
| `401 Unauthorized` | Authorization 값 또는 액세스 토큰이 유효하지 않음 | 인증 오류 메시지 |
| `500 Internal Server Error` | DB 삭제 또는 Redis 무효화 등 철회 후속 처리 실패 | `Internal server error.` |
