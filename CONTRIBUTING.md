# 기여 가이드

## Pull request 제목

Pull request 제목은 다음 형식을 사용합니다.

```text
<type>(<scope>): <한국어 요약>
```

예시:

```text
feat(food): 음식 이미지 추천 기능 추가
fix(settings): 개인정보 동의 상태 동기화 오류 수정
refactor(batch): 먹방 수집 처리 구조 개선
docs(database): 검색 이력 인덱스 운영 절차 추가
```

### Type

| Type | 용도 |
| --- | --- |
| `feat` | 사용자 또는 운영 기능 추가 |
| `fix` | 오류 수정 |
| `refactor` | 외부 동작을 바꾸지 않는 구조 개선 |
| `test` | 테스트 추가 또는 수정 |
| `docs` | 문서만 변경 |
| `chore` | 기능과 무관한 유지보수 또는 도구 설정 |
| `ops` | 배포, 관측 또는 운영 자동화 변경 |

### Scope

기본 scope는 다음과 같습니다.

- `app`: Flutter 앱 전반
- `backend`: Backend 공통 또는 여러 Backend 모듈
- `batch`: Spring Batch
- `common`: 공통 JPA 엔티티와 Common module
- `food`, `member`, `auth`, `likes`, `searchhistory`, `settings`: 해당 Backend 도메인 또는 기능 모듈
- `database`: 스키마, 인덱스와 데이터베이스 문서
- `seed`: 음식 시드와 시드 처리 계약
- `automation`: Codex 자동화와 자동화 스크립트
- `assets`: 이미지 등 정적 자산
- `build`: 빌드, 의존성, CI와 개발 도구 설정
- `project`: 저장소 루트 또는 세 개 이상의 영역에 걸친 변경

목록에 없는 scope가 변경 영역을 더 정확하게 나타내면 기존 명명 방식과 충돌하지 않는 소문자 영문 scope를 사용할 수 있습니다. 여러 영역을 변경하더라도 PR의 핵심 목적을 나타내는 scope 하나를 선택하고, 핵심 영역을 정하기 어려운 횡단 변경에는 `project`를 사용합니다.

제목의 요약은 변경 목적이 드러나는 간결한 한국어 명사형으로 작성하고 마침표를 붙이지 않습니다.

## Pull request 작성

- 하나의 PR에는 하나의 목적을 담습니다.
- 아직 리뷰 준비가 끝나지 않았다면 Draft PR로 생성합니다.
- `.github/pull_request_template.md`의 항목을 작성하고 실행한 검증만 선택합니다.
- UI 변경에는 전후 스크린샷 또는 영상을 첨부합니다.
- API 변경에는 관련 엔드포인트 문서와 모듈 README 변경을 포함합니다.
- DB 변경에는 마이그레이션 적용 순서와 롤백 방법을 설명합니다.
- 리뷰 중 발견한 범위 밖의 개선은 별도 이슈로 분리합니다.

## 병합

기본 병합 방식은 Squash merge를 권장합니다. 이때 PR 제목이 최종 커밋 제목으로 사용될 수 있으므로 병합 전에 제목 형식을 다시 확인합니다.
