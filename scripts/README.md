# 스크립트 안내

`scripts/`의 실행 스크립트, 의존성 파일과 테스트 파일의 역할을 정리한 문서입니다.
아래 명령은 저장소 루트에서 실행하는 것을 기준으로 합니다.
`<english-name>`, `<PR 번호>` 같은 표기는 실제 입력값으로 바꿉니다.

## 파일 목록

| 파일 | 용도 |
| --- | --- |
| [verify-server.sh](verify-server.sh) | 공통 모듈, Backend, Batch의 검사와 Javadoc 생성 |
| [merge-pr.sh](merge-pr.sh) | PR 상태와 CI 결과를 확인한 뒤 `main`으로 병합 |
| [build-internal-testflight.sh](build-internal-testflight.sh) | 내부 TestFlight 검증용 iOS Archive와 IPA 생성 |
| [build_legal_site.py](build_legal_site.py) | 법적 문서·고객지원·개발자 정적 사이트 생성 및 최신성 검사 |
| [build_food_catalog.py](build_food_catalog.py) | 음식 JSON에서 요리 유형별 전체 목록·이미지·레시피 유무 문서 생성 및 `--check` 최신성 검사 |
| [food_image_assets.py](food_image_assets.py) | 음식 PNG 누락·규격·검토 검사와 후보 승인·재생성 요청 관리 |
| [optimize_food_images.py](optimize_food_images.py) | PNG 원본에서 WebP 파생본과 업로드 manifest 생성 |
| [inspect_food_image.py](inspect_food_image.py) | 로컬 PNG 승인 상태 검사와 게시 계획 출력 |
| [food_image_publication.py](food_image_publication.py) | 승인 검사·WebP 교체·복구 이력을 담당하는 공통 모듈 |
| [publish_webp_food_image.py](publish_webp_food_image.py) | 승인된 PNG에 연결된 WebP의 신규 게시 또는 기존 객체 교체 |
| [deploy_food_images.py](deploy_food_images.py) | 마지막 성공 배포 이후 변경 PNG·신규 음식만 WebP 변환·S3 게시, `--full`로 전체 복구 |
| [upload_food_images.py](upload_food_images.py) | manifest 기반 개발 이미지 버킷 업로드와 S3·CloudFront 검증 |
| [requirements-images.txt](requirements-images.txt) | 이미지 변환용 Python 의존성 `Pillow==12.3.0` 고정 |
| [tests/](tests/) | 스크립트 및 일부 `deploy/` 도구의 Python 회귀 테스트 |

## 실행 환경

- 서버 검증: Java 21과 각 모듈의 Gradle wrapper 사용. Gradle 캐시와 의존성 다운로드 접근 필요
- iOS 빌드: macOS, Xcode, Flutter와 프로젝트의 iOS 서명 설정 필요
- PR 병합: 인증된 GitHub CLI(`gh`)와 저장소 병합 권한 필요
- Python 도구: Python 3.11 이상 사용. 이미지 변환과 전체 Python 테스트에는 Pillow 필요
- 원격 이미지 게시: AWS CLI, 대상 개발 계정의 IAM 자격 증명과 작업별 S3·CloudFront 권한 필요

이미지 도구의 의존성 설치 예시:

```bash
python3 -m venv .venv
source .venv/bin/activate
python3 -m pip install -r scripts/requirements-images.txt
```

## 서버 검증과 PR 병합

확정 검색 부하 테스트의 데이터·토큰 생성과 로컬 k6 실행은
[테스트 환경 및 실행 계획](../docs/mvp/food-search-history/search-history-ec2-load-test.md)의
합성 데이터와 토큰 준비·k6 실행 절차를 따릅니다. 운영 DB에는 테스트 SQL을 적용하지 않습니다.

부하 도구 자체 검증:

```bash
python3 -m unittest scripts.tests.test_prepare_search_load_test
npm --prefix scripts/load-test run lint
npm --prefix scripts/load-test test
RUN_K6_TESTS=1 python3 -m unittest scripts.tests.test_search_load_test_runner
```

마지막 검증은 Docker의 고정 k6 이미지와 로컬 계약 서버만 사용하며 EC2에 요청하지 않습니다.
MySQL 스키마·기존 Java JWT 검증 계약은 Backend의
`SearchLoadTestFixtureMySqlIntegrationTest`에서 Testcontainers MySQL 8.4로 검증합니다.

일반 터미널의 실제 서버 준비·정리는 `python3 scripts/load-test/manage.py prepare`와
`python3 scripts/load-test/manage.py finish`를 사용합니다. 준비 후 생성되는
`artifacts/load-test-cli/current/run-k6.sh`로 k6를 직접 실행합니다.
상세 명령과 대상·결과 보존 계약은 위 계획서의 “CLI 인수인계 상태”를 따릅니다.
배포 단계 실패 후 상태 파일만 남은 경우에는 원인 수정 후
`python3 scripts/load-test/manage.py resume`으로 기존 키·데이터를 보존하며 재개합니다.
준비·TLS·CLI 제어의 오프라인 검증은 다음 명령으로 실행합니다.

```bash
python3 -m unittest scripts.tests.test_load_test_manage scripts.tests.test_load_test_stack
```

### `verify-server.sh`

CI와 동일한 순서로 서버 모듈 전체를 검증합니다. 중간 단계가 실패하면 이후 단계는 실행하지 않습니다.

1. `common-module`: `check javadoc --no-daemon`
2. `backend`: `test javadoc --no-daemon`
3. `batch`: `test javadoc --no-daemon`

공통 모듈 검증에는 Backend의 wrapper를, 나머지 모듈에는 각 모듈의 wrapper를 사용합니다.
검사 결과와 문서는 각 모듈의 `build/` 아래에 생성됩니다.

```bash
./scripts/verify-server.sh
```

### 서버 커버리지

Java 모듈(`backend`, `batch`, `common-module`)은 `test` task가 끝나면
`jacocoTestReport`를 자동 실행해 HTML/XML 리포트를 생성합니다.
각 모듈 디렉터리에서 `./gradlew test`로 갱신할 수 있습니다.

- `backend/build/reports/jacoco/test/html/index.html`
- `batch/build/reports/jacoco/test/html/index.html`
- `common-module/build/reports/jacoco/test/html/index.html`

실패 기준은 `common-module`의 `check`에만 적용되며 라인 커버리지 최소 `80%`입니다.
공통 모듈만 검사할 때는 루트에서 `./backend/gradlew -p common-module check`를 실행합니다.
전체 서버 검증 스크립트도 이 검사를 포함합니다.

커버리지는 서비스 로직을 중심으로 측정하며, 시작 클래스·설정·DTO·JPA 엔티티 등은
모듈별로 제외합니다. Batch는 scheduler·launcher·runner와 YouTube client adapter도
제외합니다. 정확한 제외 패턴은 각 모듈의 `build.gradle`을 기준으로 확인합니다.
전체 수치뿐 아니라 변경한 핵심 흐름의 미커버 라인과 정상·실패·경계 경로를 검토합니다.

### `merge-pr.sh`

PR 번호 또는 URL 하나를 입력받아 실제 GitHub PR을 merge commit 방식으로 병합합니다.
base가 `main`이고 상태가 `OPEN`이며 draft가 아닌지 확인하고, PR 체크 완료를 기다립니다.
`Verify server modules` 체크의 성공 여부와 검사 중 head 커밋 변경 여부도 확인합니다.
마지막 대화형 질문에 동의하면 검증한 head 커밋을 지정해 병합합니다.

```bash
./scripts/merge-pr.sh <PR 번호>
```

저장소 절차상 사용자의 명시적인 병합 지시가 있는 열린 `develop -> main` PR에 사용합니다.
스크립트 자체는 head 브랜치가 `develop`인지 검사하지 않으므로 실행 전에 별도로 확인해야 합니다.
관련 절차는 [프로젝트 작업 지침](../AGENTS.md)과 [서버 배포 파이프라인](../docs/server-deployment-pipeline.md)을 참고합니다.

## 내부 TestFlight 빌드

### `build-internal-testflight.sh`

양의 정수 빌드 번호 하나를 받아 `flutter build ipa --release`를 실행합니다.
운영 환경을 유지하면서 `ENABLE_INTERNAL_CRASH_TEST=true`, `ENABLE_CRASHLYTICS_TEST=false`를 지정하고,
`ios/ExportOptions-InternalTestFlight.plist`로 내부 전용 Archive와 IPA를 생성합니다.
산출물은 Flutter의 `build/ios/` 아래에 생성되며 업로드는 별도 수동 단계입니다.

```bash
bash scripts/build-internal-testflight.sh <미사용 빌드 번호>
bash scripts/build-internal-testflight.sh --help
```

빌드 번호의 미사용 여부는 스크립트가 조회하지 않으므로 App Store Connect에서 확인해야 합니다.
자세한 검증 흐름은 [내부 TestFlight 크래시 검증](../docs/privacy/internal-testflight-crash-verification.md)을 참고합니다.

## 정적 사이트 생성

### `build_legal_site.py`

`legal-site/documents.json`에 지정된 Markdown 원문, `docs/support.md`, `website-draft/`를 읽어
`legal-site/public/legal/`에 HTML, CSS, 원문 SHA-256 manifest와 개발자 사이트 자산을 생성합니다.
기존 버전별 HTML의 내용이 달라지면 오류를 내므로, 게시된 법적 문서를 변경할 때는 새 버전을 추가해야 합니다.

```bash
python3 scripts/build_legal_site.py
python3 scripts/build_legal_site.py --check
```

기본 실행은 로컬 산출물을 작성합니다. `--check`는 임시 디렉터리에 생성한 결과와 기존 산출물을 비교하고,
불일치하면 실패합니다. 원격 배포는 수행하지 않습니다.
원문과 배포 구성은 [법적 문서 사이트 안내](../legal-site/README.md)를 참고합니다.

## 음식 이미지 관리

이미지 도구는 로컬 PNG 원본과 원격 제공용 WebP 파생본을 구분합니다.
PNG 원본은 `assets/images/foods/`에 보존하고, 원격 게시에는 `webp-v1/` 아래 WebP만 허용합니다.
일반적인 흐름은 후보 검토·승인 → PNG 점검 목록 준비 → WebP 변환 → 게시 계획 검사 → 게시입니다.

### `food_image_assets.py`

`seed/cuisines/`의 음식 시드와 PNG를 대조하고, 후보 검토 및 재생성 요청을 관리합니다.
이미지를 직접 생성하는 도구는 아니며 생성 프롬프트·검토 계획 출력과 로컬 파일 검증·적용을 담당합니다.

| 명령 | 역할과 변경 범위 |
| --- | --- |
| `missing` | 누락된 PNG 파일명 출력. 누락이 있으면 종료 코드 `1` |
| `prompts` | 누락 음식의 이미지 생성 프롬프트와 출력 경로를 JSON 줄 단위로 출력 |
| `review-plans` | 누락 음식의 참고 이미지·후보 생성·검토 계획 출력 |
| `validate` | 전체 시드 음식의 PNG 누락·규격 검사 |
| `validate-review` | 지정 음식의 시각 명세·후보 평가·최종 이미지 검토 계약 검사 |
| `approve-new-image` | 신규 후보를 승인하고 평가 정보와 최종 PNG에 반영 |
| `request-regeneration` | 기존 이미지 해시와 사유를 담은 재생성 요청 저장 |
| `list-regeneration-requests` | 재생성 요청 조회 |
| `regeneration-plans` | 처리 대상 재생성 요청의 계획 출력 |
| `mark-regeneration-ready` | 평가 검증 후 후보 준비 완료 상태로 변경 |
| `mark-regeneration-review-required` | 평가 파일이 있는 요청을 사람 검토 필요 상태로 변경 |
| `approve-regeneration` | 재생성 후보 승인과 선택 후보·해시 기록 |
| `cancel-regeneration` | 활성 재생성 요청 취소 |
| `apply-regeneration` | 승인 후보로 기존 PNG를 교체하고 요청을 완료 상태로 변경 |

```bash
python3 scripts/food_image_assets.py missing
python3 scripts/food_image_assets.py validate
python3 scripts/food_image_assets.py validate-review --english-name <english-name>
python3 scripts/food_image_assets.py list-regeneration-requests
```

주요 옵션은 음식 지정용 `--english-name`, 후보 지정용 `--candidate`, 사유 입력용 `--reason`,
반복 가능한 `--reference`와 `--instruction`입니다. 입력·산출물 위치는 `--seed-directory`,
`--image-directory`, `--reference-directory`, `--review-directory`, `--requests-file`로 조정합니다.
기본 검토 경로는 `artifacts/food-image-review/`, 요청 파일은 `seed/food-image-regeneration-requests.json`입니다.
명령별 승인 조건과 사용 예시는 [음식 이미지 생성 자동화 안내](../docs/automation/food-image-generation-automation.md)를 참고합니다.

### `optimize_food_images.py`

PNG manifest의 경로·크기·해시를 검사한 뒤 정적 `941×1672` PNG를 같은 해상도의 WebP로 변환합니다.
Pillow의 WebP 인코더를 사용하며 품질은 `82`, 인코딩 method는 `6`입니다.
원본보다 작은 파생본만 허용하고 기존 출력 디렉터리를 덮어쓰지 않습니다.

```bash
python3 scripts/optimize_food_images.py \
  --manifest <PNG manifest 경로> \
  --source-root . \
  --output-root <새 출력 디렉터리>
```

출력 디렉터리에 `assets/images/foods/webp-v1/*.webp`, 원본 PNG 해시를 연결한 `webp-manifest.json`,
용량 감소와 인코더 정보를 담은 `summary.json`을 생성합니다.
manifest 계약과 변환 절차는 [음식 이미지 최적화 안내](../docs/food-image-optimization.md)를 참고합니다.

### `inspect_food_image.py`

시드, 시각 명세, 후보 평가, 승인 해시와 최종 PNG의 일치 여부를 검사해 단일 이미지 게시 계획을 출력합니다.
`--request-id`를 지정하면 사람 승인과 로컬 적용이 완료된 재생성 요청을 검사합니다.
공통 승인 검사는 `food_image_publication.py`를 재사용합니다.

```bash
python3 scripts/inspect_food_image.py --english-name <english-name>
python3 scripts/inspect_food_image.py --english-name <english-name> --request-id <요청 ID>
```

`--root`로 저장소 위치를 지정할 수 있습니다. 이 파일의 CLI는 PNG 직접 게시를 금지하며,
`--apply`를 주어도 오류로 종료합니다. 실제 게시에는 아래 WebP 도구를 사용합니다.

### `food_image_publication.py`

직접 실행하는 CLI가 아닌 공통 모듈입니다. `inspect_food_image.py`와 `publish_webp_food_image.py`에서
재사용하는 PNG 승인 검사, WebP 조건부 교체, 이전 S3 버전 검증과 복구 이력 기록을 담당합니다.

### `publish_webp_food_image.py`

승인된 PNG와 WebP manifest의 `sourcePngSha256` 연결을 검사해 단일 음식의 WebP를 게시합니다.
기본 실행은 계획만 출력하며, `--apply`를 지정해야 AWS에 변경을 적용합니다.

```bash
python3 scripts/publish_webp_food_image.py \
  --english-name <english-name> \
  --manifest <WebP 출력 디렉터리>/webp-manifest.json
```

실제 신규 게시에는 `--apply --bucket <개발 버킷> --base-url <CloudFront HTTPS origin>`을 추가합니다.
기존 이미지 교체에는 `--request-id`, `--previous-manifest`, `--distribution-id`도 필요합니다.
현재·이전 manifest 옆에는 각각 해당 manifest가 참조하는 이미지 파일이 있어야 합니다.
교체 시 이전 S3 버전 정보를 보존하고 조건부 쓰기, CloudFront 무효화와 다운로드 해시 검증을 수행합니다.
복구 이력은 `artifacts/food-image-publication/`의 JSONL 파일에 누적합니다.
승인·교체 조건은 [음식 이미지 게시 안내](../docs/food-image-publication.md)를 참고합니다.

### `upload_food_images.py`

manifest 전체의 경로·중복·규격·해시를 검사하고 여러 WebP를 개발 S3 버킷에 업로드하는 도구입니다.
`--apply`가 없으면 로컬 검증 결과와 대상 개수·용량만 출력합니다.

```bash
python3 scripts/upload_food_images.py \
  --manifest <WebP 출력 디렉터리>/webp-manifest.json \
  --source-root <WebP 출력 디렉터리>
```

실제 업로드에는 `--apply --bucket <개발 버킷> --base-url <CloudFront HTTPS origin>`을 추가합니다.
리전은 `ap-northeast-2`이며 개발 버킷 이름 규칙, 동일 계정 IAM 주체와 CloudFront origin 형식을 검사합니다.
새 키만 조건부 생성하고 기존 객체는 내용·메타데이터가 같을 때 재사용합니다.
다른 내용으로 덮어쓰거나 원격 객체를 삭제하지 않습니다.
업로드 후 S3 체크섬·메타데이터와 CloudFront 다운로드 해시를 검사합니다.
이 도구는 시각 평가 파일을 직접 검사하지 않으므로 개별 승인 흐름에는 `publish_webp_food_image.py`를 사용합니다.

## 테스트 파일

| 파일 | 검증 대상 |
| --- | --- |
| [test_build_legal_site.py](tests/test_build_legal_site.py) | Markdown 렌더링, 정적 사이트 생성과 산출물 검사 |
| [test_food_image_assets.py](tests/test_food_image_assets.py) | 시드·PNG·검토 계약, 후보 승인과 재생성 요청 흐름 |
| [test_optimize_food_images.py](tests/test_optimize_food_images.py) | WebP 변환, 원본 보존과 잘못된 입력 거부 |
| [test_food_image_publication.py](tests/test_food_image_publication.py) | PNG 승인·게시 계획, 교체 검증과 복구 이력 |
| [test_publish_webp_food_image.py](tests/test_publish_webp_food_image.py) | 승인 PNG와 현재·이전 WebP의 연결 및 게시 흐름 |
| [test_upload_food_images.py](tests/test_upload_food_images.py) | manifest·대상 검사, 조건부 업로드와 전달 검증 |
| [test_internal_testflight_build.py](tests/test_internal_testflight_build.py) | 내부 전용 export 설정, 빌드 인자와 잘못된 입력 거부 |
| [test_ecr_image_exists.py](tests/test_ecr_image_exists.py) | `deploy/ecr-image-exists.sh`의 ECR 이미지 존재 판정과 AWS 오류 전파 |
| [test_tls_script.py](tests/test_tls_script.py) | `deploy/tls.sh`의 인증서 발급 도메인과 갱신 인자 |
| [test_validate_deploy_env.py](tests/test_validate_deploy_env.py) | `deploy/validate-env.sh`의 필수 설정·중복·모듈 간 설정 일치 검사 |
| [__init__.py](tests/__init__.py) | 테스트 디렉터리의 Python 패키지 표시 |

전체 Python 회귀 테스트 실행:

```bash
python3 -m unittest discover -s scripts/tests -p 'test_*.py'
```

`__pycache__/`와 `*.pyc`는 Python 실행 시 생성되는 캐시이며 직접 실행하거나 수정하는 스크립트가 아닙니다.
