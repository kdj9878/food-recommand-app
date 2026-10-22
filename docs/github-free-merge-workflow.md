# GitHub Free 안전 병합 절차

이 저장소는 유료 브랜치 보호 기능을 사용하지 않는 경우에도 CI에 실패한 변경이
운영 서버에 배포되지 않도록 Pull Request 검증과 로컬 병합 스크립트를 사용한다.

GitHub Free 비공개 저장소에서는 Ruleset 또는 protected branch로 Merge 버튼을
강제로 차단할 수 없다. 따라서 이 절차는 기술적인 완전 강제가 아니라 저장소
운영 규칙이다. 웹의 Merge 버튼을 직접 누르지 않고 반드시 아래 스크립트를 통해
병합한다.

## 1. 보호 범위

```text
develop에 변경 push
  -> develop -> main PR 생성
  -> Server CI 실행
  -> merge-pr.sh가 CI 성공 확인
  -> 확인한 동일 commit만 main에 병합
  -> Server deploy가 서버 모듈 재검증
  -> 성공한 경우에만 이미지 빌드 및 EC2 배포
```

두 단계로 실패를 방지한다.

1. [`server-ci.yml`](../.github/workflows/server-ci.yml)이 PR에서 서버 모듈을
   검증한다.
2. [`server-deploy.yml`](../.github/workflows/server-deploy.yml)의
   `build-images` Job은 `verify` Job이 성공해야만 실행되고, `deploy` Job은 이미지 준비가
   완료된 뒤에만 실행된다. 이미지 준비와 배포가 분리되어 배포만 실패하면 실패한
   `deploy` Job만 재실행할 수 있다.

Ruleset이 없어 잘못된 변경이 `main`에 들어가는 것까지 GitHub가 막아주지는
않지만, 서버 검증 실패 시 운영 EC2 배포는 중단된다.

## 2. GitHub CLI 준비

macOS에서 GitHub CLI를 설치한다.

```bash
brew install gh
```

GitHub 계정으로 인증한다.

```bash
gh auth login
gh auth status
```

저장소를 읽고 PR을 병합할 수 있는 계정으로 로그인해야 한다.

## 3. PR 생성

`develop` 브랜치의 변경을 push한 후 `main` 대상 PR을 생성한다.

```bash
gh pr create --base main --head develop
```

프로젝트의 PR 템플릿에 맞게 제목과 내용을 작성한다. Draft PR은 안전 병합
스크립트가 거부한다.

## 4. 검증 후 병합

프로젝트 루트에서 PR 번호를 전달한다.

```bash
./scripts/merge-pr.sh <PR 번호>
```

예시:

```bash
./scripts/merge-pr.sh 12
```

PR URL도 사용할 수 있다.

```bash
./scripts/merge-pr.sh https://github.com/kdj9878/food-recommand-app/pull/12
```

스크립트는 다음 순서로 동작한다.

1. GitHub CLI 설치와 로그인 상태를 확인한다.
2. PR 대상 브랜치가 `main`인지 확인한다.
3. PR이 열려 있고 Draft 상태가 아닌지 확인한다.
4. 모든 PR 검사가 끝날 때까지 기다리고 실패하면 종료한다.
5. `Verify server modules` 검사가 실제로 존재하고 성공했는지 확인한다.
6. 검사 도중 PR head commit이 바뀌지 않았는지 확인한다.
7. 사용자에게 최종 확인을 받은 후 merge commit 방식으로 병합한다.
8. `--match-head-commit`을 사용해 검증한 commit과 실제 병합 대상이 다르면
   GitHub가 병합을 거부하도록 한다.

## 5. 실패 시 대응

CI가 실패하면 스크립트가 병합하지 않고 종료한다. GitHub Actions 로그에서 실패
원인을 수정하고 `develop`에 새 커밋을 push한 뒤 같은 명령을 다시 실행한다.

```bash
./scripts/merge-pr.sh <PR 번호>
```

검사 도중 새 commit이 push된 경우에도 스크립트가 종료한다. 새로운 commit에 대한
검증이 필요하므로 명령을 다시 실행한다.

## 6. 운영 규칙

- `main`에는 직접 push하지 않는다.
- GitHub 웹의 Merge 버튼을 직접 사용하지 않는다.
- 모든 변경은 `develop -> main` PR을 거친다.
- PR 병합에는 `./scripts/merge-pr.sh`만 사용한다.
- `Server deploy`가 실패하면 EC2 상태와 애플리케이션 로그를 확인한다.

## 7. 한계

저장소 관리자 본인이 웹에서 직접 병합하거나 `main`에 push하는 행동을 GitHub
Free 비공개 저장소가 차단하지는 않는다. 이 스크립트는 실수를 줄이고 검증한
commit만 병합하기 위한 도구이며 서버 측 접근 제어를 대체하지 않는다.
