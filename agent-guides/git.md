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
