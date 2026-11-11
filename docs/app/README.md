# Flutter 앱 문서

Flutter 앱의 구조, 주요 사용자 흐름, 로컬 정책과 테스트 방법을 정리한다.
백엔드 엔드포인트의 요청·응답 형식은 [`../api/`](../api/README.md)에서 관리한다.

## 문서 목록

| 순서 | 문서 | 설명 |
| --- | --- | --- |
| 1 | [아키텍처](architecture.md) | 계층, 의존성 생성, 데이터 흐름 |
| 2 | [인증 흐름](authentication-flow.md) | 세션 복원, 로그인, 로그아웃, 회원 탈퇴 |
| 3 | [Apple 로그인 구현 설계](apple-sign-in-design.md) | 계정 정책, iOS 설정, 서버 검증과 token 철회 |
| 4 | [검색 흐름](search-flow.md) | 조건 입력, 검색 확정, 선택 이벤트 |
| 5 | [추천 흐름](recommendation-flow.md) | 게스트·회원 추천, 노출 및 선택 |
| 6 | [이력 활용 동의 흐름](history-usage-consent-flow.md) | 통합 동의 관리, 철회 확인과 추천 전환 |
| 7 | [행동 이벤트 전송](behavior-event-delivery.md) | 멱등 ID, 임시 큐, 재전송 |
| 8 | [로컬 저장소 정책](local-storage-policy.md) | 저장 위치, 수명, 민감 정보 |
| 9 | [오류 처리](error-handling.md) | 오류 변환, 사용자 노출, 비치명 오류 |
| 10 | [화면 이동](screen-navigation.md) | 화면 관계와 반환 데이터 |
| 11 | [튜토리얼과 온보딩](tutorial-and-onboarding.md) | 노출 조건과 완료 상태 |
| 12 | [테스트 가이드](testing-guide.md) | 테스트 범위, 실행 명령, 작성 기준 |
| 13 | [앱 업데이트 안내](app-update-flow.md) | 서버 버전 정책, 필수 업데이트와 API 차단 |

개인정보 동의 항목과 서버의 수집·삭제 기준은
[이력 활용 동의와 추천 운영 정책](../privacy/history-usage-consent-policy.md)을 따른다.

## 문서 작성 원칙

- 현재 코드에 구현된 동작만 현재 사양으로 기록한다.
- API 필드와 오류 응답은 앱 문서에 복제하지 않고 API 문서로 연결한다.
- 정책이 바뀌면 코드, 테스트, 관련 앱 문서를 같은 변경 단위로 갱신한다.
- 토큰, 광고 ID, 환경변수의 실제 운영 값은 문서에 기록하지 않는다.
