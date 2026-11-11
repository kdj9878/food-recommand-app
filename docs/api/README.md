# 백엔드 API 명세

이 디렉터리는 Spring Modulith 모듈별 HTTP API 명세를 관리한다. 실제 Controller와 응답 record를 기준으로 작성하며, API 변경 시 코드와 해당 모듈 문서를 함께 수정한다.

## 모듈별 문서

| 모듈 | 문서 | 현재 HTTP API |
| --- | --- | --- |
| `common` | [공통 API 규약](common/README.md) | 앱 버전 정책, 공통 헤더와 오류 응답 |
| `food` | [음식 API](food/README.md) | 있음 |
| `likes` | [좋아요 API](likes/README.md) | 있음 |
| `member` | [회원 및 인증 API](member/README.md) | 있음 |
| `searchhistory` | [검색 이력 API](searchhistory/README.md) | 있음 |
| `settings` | [설정 API](settings/README.md) | 미구현 |

## 기본 규칙

- 기본 Content-Type은 JSON 요청에서 `application/json`이다.
- 인증이 필요한 API는 `Authorization: Bearer {accessToken}` 헤더를 사용한다.
- 요청 추적에는 `X-Request-Id` 헤더를 사용한다.
- 음식 분류 명칭은 `country`가 아니라 `cuisineType`과 `cuisineTypeCodes`를 사용한다.
- 음식 영문명은 API에 노출하지 않는다.
- 공통 오류 형식은 [공통 API 규약](common/README.md)을 따른다.
- 이력 수집과 개인화 추천 API의 동의 기준은
  [이력 활용 동의와 추천 운영 정책](../privacy/history-usage-consent-policy.md)을 따른다.
