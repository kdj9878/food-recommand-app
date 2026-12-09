# Git 작업 지침

커밋·브랜치 생성/전환·push·PR 조회/생성/변경·병합 전에 이 파일을 읽는다. 로컬 Git 상태·diff·로그만 조회하는 작업은 제외한다.

## 커밋

- 제목은 `<type>(<scope>): <한국어 요약>`으로 작성한다. type·scope는 소문자 영문, scope 필수, 요약은 목적을 드러내는 간결한 한국어 명사형이며 마침표를 붙이지 않는다.
- type: `feat` 기능 추가, `fix` 오류 수정, `refactor` 동작 유지 구조 개선, `test` 테스트, `docs` 문서만 변경, `chore` 기능 무관 유지보수·도구 설정, `ops` 배포·관측·운영 자동화.
- scope: `app` Flutter, `backend` Backend 공통·여러 모듈, `batch` Spring Batch, `common` 공통 JPA·모듈, `food`·`member`·`auth`·`likes`·`searchhistory` 해당 도메인, `database` 스키마·인덱스·DB 문서, `seed` 시드·처리 계약, `automation` Codex 자동화·스크립트, `assets` 정적 자산, `build` 빌드·의존성·CI·개발 도구, `project` 루트·3개 이상 영역.
- 더 정확한 scope는 기존 명명과 충돌 없는 소문자 영문으로 추가 가능하다. 여러 영역도 핵심 목적의 scope 하나를 쓰며 핵심이 불명확한 횡단 변경은 `project`를 쓴다.
- `privacy`는 scope로 쓰지 않는다. 동의 변경은 실제 영향에 따라 `member`·`auth`·`app`, 여러 영역의 정책 문서는 `project`를 쓴다.
- 필요한 본문은 한국어 bullet로 이유·주요 동작·검증을 기록한다. 커밋 전 형식·scope·한국어 요약·본문 언어를 확인한다.

## 브랜치와 Pull Request

- `main`은 운영 배포 기준, `develop`은 다음 배포 통합 브랜치다. 일반 작업·커밋은 `develop`에서 직접 진행하며 명시적 요청 없이 브랜치를 생성·전환하지 않는다.
- 현재 브랜치가 다르면 사용자 승인 작업 브랜치에서 계속한다. 대상이 불명확하면 작업 전 확인한다. 별도 브랜치명은 기능 `feature/기능명`·`feat/기능명`, 버그 `bugfix/버그명`·`fix/버그명`, 운영 긴급 수정 `hotfix/버그명`이다.
- `develop`에 커밋된 변경의 운영 반영은 새 브랜치로 옮기지 않고 `develop` push 후 `develop -> main` PR을 생성한다. PR은 `origin/main..develop` 전체 커밋을 포함한다. 생성 전 `git log --oneline origin/main..develop`과 GitHub 비교 화면의 base·head·커밋 수를 확인한다.
- 음식 추가 PR 본문에 `추가된 음식` 목록(한글명·`cuisineType`·카테고리)을 작성한다. base/head 전체 변경 기준으로 신규 음식만 포함하고 기존 수정·삭제는 섞지 않는다.
- push 대상은 원격 브랜치다. "PR에 push" 또는 상태 확인 없는 특정 PR 갱신 표현을 쓰지 않는다.
- 후속 커밋의 기존 PR 포함 여부는 먼저 `git fetch origin`과 GitHub 화면/API로 `OPEN`·`MERGED`·`CLOSED` 상태를 확인한다. 같은 head push는 `OPEN` PR에만 포함되며 병합·종료 PR은 바뀌지 않는다.
- 배포 PR 병합 후 `develop`에 새 커밋을 push하면 `origin/main..origin/develop`에 새 커밋만 남는지 확인하고 새 `develop -> main` PR을 생성한다.
- PR 요청의 현재 브랜치·base/head가 불명확하면 push 전 확인한다. 임의 브랜치 생성·push는 금지한다.
- "커밋 후 머지" 요청도 로컬 `main` 직접 병합·push 없이 커밋 후 절차에 맞는 PR을 생성하고 검증을 기다린다.
- `main` 병합은 사용자 명시 지시와 열린 `develop -> main` PR·필수 CI 성공을 확인한 뒤 `./scripts/merge-pr.sh <PR 번호>`로만 수행한다.
- push·병합 직전 `git branch --show-current`, `git status --short`, 대상과의 커밋 차이를 재확인하고 실제 head/base를 알린다.
- 잘못된 push·PR 발견 시 추가 변경을 중단하고 원격 변경 여부부터 보고한다. 원격 브랜치 삭제·PR 종료·히스토리 수정은 사용자 확인 후 수행한다.
