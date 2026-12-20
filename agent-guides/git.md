# Git 작업 지침

커밋·브랜치 생성/전환·push·PR 조회/생성/변경·병합 전에 이 파일을 읽는다. 로컬 Git 상태·diff·로그만 조회하는 작업은 제외한다.

공통 커밋 형식·브랜치·push·PR 규칙은 전역 `~/.codex/AGENTS.md`에서 관리한다. 아래는 이 프로젝트에 추가로 적용하는 지침이다.

## 커밋 scope

- scope: `app` Flutter, `backend` Backend 공통·여러 모듈, `batch` Spring Batch, `common` 공통 JPA·모듈, `food`·`member`·`auth`·`likes`·`searchhistory` 해당 도메인, `database` 스키마·인덱스·DB 문서, `seed` 시드·처리 계약, `automation` Codex 자동화·스크립트, `assets` 정적 자산, `build` 빌드·의존성·CI·개발 도구, `project` 루트·3개 이상 영역.
- `privacy`는 scope로 쓰지 않는다. 동의 변경은 실제 영향에 따라 `member`·`auth`·`app`, 여러 영역의 정책 문서는 `project`를 쓴다.

## 음식 추가 Pull Request

- 음식 추가 PR 본문에 `추가된 음식` 목록(한글명·`cuisineType`·카테고리)을 작성한다. base/head 전체 변경 기준으로 신규 음식만 포함하고 기존 수정·삭제는 섞지 않는다.

## 병합

- 전역 병합 조건을 충족한 뒤 `./scripts/merge-pr.sh <PR 번호>`로만 `main`에 병합한다.
- `Verify server modules`와 `Validate PR body` CI가 모두 성공해야 한다. 누락·대기·실패·건너뜀 상태에서는 병합하지 않는다.
- PR 생성·수정 전 `python3 scripts/check_pr_body.py < 본문파일`로 템플릿의 필수 섹션·순서·체크 항목·빈 설명을 검사한다. 근거 없는 항목은 미체크로 남긴다.
- 게시 후에는 GitHub의 실제 제목·본문·base/head를 작성본과 비교하고 `python3 scripts/check_pr_body.py --pr <PR 번호>`로 최신 본문을 다시 검사한다. 불일치·조회 실패 시 완료로 처리하지 않는다.
- 본문 수정은 커밋 SHA를 바꾸지 않는다. CI는 `edited` 이벤트에도 실행하며, 병합 스크립트는 사용자 확인 전·후 최신 본문을 별도로 검사한다.
- `main`의 GitHub ruleset 필수 상태 검사에는 `Validate PR body`를 추가해야 한다. 새 워크플로를 원격에 반영하고 실행을 확인한 뒤 기존 필수 검사·보호 규칙을 보존하면서 추가한다. 로컬 스크립트 수정만으로 GitHub UI의 병합이 차단되지는 않는다.
