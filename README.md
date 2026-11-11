# Recommend Food App

음식 추천 Flutter 앱입니다. Spring Boot 백엔드와 Spring Batch 수집 서버를 함께 사용합니다.

음식 이미지 저장소 이전은 [S3·CloudFront 저장·제공 설계](docs/food-image-storage-design.md)를
기준으로 진행합니다. 개발 인프라 생성과 이미지 62개 업로드·해시 검증, Backend URL 변환 구현을 마쳤습니다.
Batch의 local/S3 이미지 존재 확인도 구현했으며 실제 AWS 실행 역할 검증은 배포 전에 수행합니다.
Backend 실행에는 `FOOD_IMAGES_BASE_URL`에 환경별 HTTPS 이미지 origin을 반드시 설정해야 합니다.
Backend는 음식 이미지 파일을 직접 제공하지 않으며 실제 환경 설정과 배포는 아직 수행하지 않았습니다.
실제 AWS 구성 절차는 [음식 이미지 인프라 구성](docs/food-image-infrastructure.md)을 참고합니다.
개발 이미지 전송과 검증 결과는 [개발 음식 이미지 업로드](docs/food-image-upload.md)에 기록합니다.
이후 승인된 신규 이미지와 재생성 결과의 게시 도구는 [승인 이미지 S3 게시](docs/food-image-publication.md)를 참고합니다.
앱 캐시 검증 결과와 환경별 배포 진입 조건은 [음식 이미지 전환 검증](docs/food-image-rollout.md)에 정리합니다.

## 구성

| 경로 | 역할 |
| --- | --- |
| `lib/` | Flutter 앱 소스 |
| `assets/images/logo/` | 앱 로고 이미지 |
| `assets/images/foods/` | S3에 업로드하는 승인된 음식 이미지 원본 |
| `assets/images/food-references/` | 이미지 자동화에 사용할 로컬 참고 이미지. Git 제외 |
| `artifacts/food-image-review/` | 음식별 시각 명세, 후보와 사실성 평가. 전체 Git 제외 |
| `docs/app/` | Flutter 앱 아키텍처와 주요 흐름 문서 |
| `docs/api/` | 백엔드 API 엔드포인트별 명세 |
| `docs/database/` | Repository 쿼리와 데이터베이스 인덱스 추적 문서 |
| `docs/automation/` | 로컬 Codex 자동화의 데이터 계약과 운영 절차 |
| `docs/privacy/` | 개인정보 동의와 이력 활용 운영 정책 |
| `.env.example` | 앱 환경 설정 예시 |
| `.env` | 로컬 앱 환경 설정. Flutter asset으로 포함되며 Git 추적에서 제외됨 |
| `backend/` | 음식 추천 API 서버 |
| `batch/` | YouTube 먹방 영상 수집/정리 배치 |
| `common-module/` | 백엔드와 배치가 공유하는 JPA 엔티티 |
| `seed/cuisines/` | 요리 유형별 음식/AI 레시피 통합 시드 JSON |
| `seed/food-image-regeneration-requests.json` | 기존 음식 이미지 재생성 요청 이력 |

## 주요 기능

- 음식 추천 목록 조회
- 중앙 음식 카드와 양옆 사진 미리보기를 좌우로 탐색하는 추천 캐러셀
- 요리 유형, 카테고리 조건 기반 추천
- 음식 이름, 요리 유형, 카테고리, 태그 기반 검색
- 음식 상세, AI 레시피, 먹방 영상 조회
- Google SSO 로그인/회원가입
- Apple 로그인/회원가입 (iOS)
- 음식 좋아요와 좋아요 음식 룰렛
- 회원 프로필과 추천 조건 변경, 회원 탈퇴
- 최초 진입과 주요 기능별 온보딩
- 음식 상세 배너와 추천 목록 초기화 전면 광고

## 사전 준비

- Flutter SDK
- Android Studio 또는 Xcode
- JDK 21
- MySQL 8.x
- 백엔드 실행 환경

로컬 DB는 백엔드/배치가 함께 사용합니다.

```sql
CREATE DATABASE `food-recommend-service`
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_unicode_ci;
```

## 앱 환경변수

예시 파일을 복사해 루트 `.env`와 `.env.prod`를 준비합니다. 기존 파일이 있으면
보존하고 필요한 항목만 수정합니다. 두 파일은 Flutter asset으로 등록되므로
OAuth 클라이언트 ID 같은 공개 설정만 넣고, 클라이언트 보안 비밀번호나 서버 secret은
넣지 않습니다.

```bash
test -e .env || cp .env.example .env
test -e .env.prod || cp .env.prod.example .env.prod
```

```properties
GOOGLE_CLIENT_ID=...
GOOGLE_SERVER_CLIENT_ID=...
API_BASE_URL=http://localhost:8080
```

| 빌드 | Google OAuth 환경파일 |
| --- | --- |
| Debug / `crashlyticsTest` flavor | `.env` (개발) |
| 일반 Profile / Release | `.env.prod` (운영) |

운영 파일의 `GOOGLE_CLIENT_ID`는 운영 Google Cloud 프로젝트의 iOS OAuth 클라이언트,
`GOOGLE_SERVER_CLIENT_ID`는 같은 프로젝트의 웹 OAuth 클라이언트를 사용합니다.
`GOOGLE_REVERSED_CLIENT_ID`는 iOS 클라이언트 ID에서 `.apps.googleusercontent.com`을
제거하고 `com.googleusercontent.apps.`를 앞에 붙인 로그인 복귀 URL scheme입니다.
Xcode의 일반 Profile/Release 설정도 `.env.prod`를 포함하므로 값에 따옴표를 붙이지 않고,
주석에는 `//`를 사용합니다. 개발 iOS URL scheme은 `Info-Debug.plist`에 유지합니다.
운영 파일이 없거나 필수 OAuth ID가 비어 있으면 앱 초기화를 중단합니다.
빌드 전에 두 환경파일이 모두 필요하며 `.env.prod`는 Git에 올리지 않습니다.

iOS 운영 광고 설정은 `.env.prod`의 `ADMOB_IOS_APP_ID`,
`ADMOB_IOS_BANNER_ID`, `ADMOB_IOS_INTERSTITIAL_ID`에 지정합니다.
앱 ID는 Xcode의 Info.plist에, 광고 단위 ID는 Flutter 초기화 시 적용됩니다.
세 값은 같은 AdMob 앱에서 발급받으며, 계정 변경 시 모두 교체하고 새 빌드를 배포합니다.
Debug/Profile은 Google 테스트 광고 단위를 사용하며 Debug의 네이티브 앱 ID도 테스트용입니다.
Release에서 광고 단위 설정이 누락되거나 잘못되면 설정 오류 화면을 표시합니다.

Debug/Profile 빌드의 `API_BASE_URL`은 선택된 환경파일, `--dart-define`, 플랫폼별 개발
기본값 순서로 결정됩니다. `.env`에 값이 있으면
`--dart-define=API_BASE_URL=...`보다 우선하므로 VS Code 실행 구성의 주소를
사용하려면 `.env`에서 `API_BASE_URL`을 비워 둡니다.

실행 환경별 `API_BASE_URL` 예시:

```properties
# iOS Simulator
API_BASE_URL=http://localhost:8080

# Android Emulator
API_BASE_URL=http://10.0.2.2:8080

# 실기기
API_BASE_URL=http://<Mac-IP>:8080
```

Debug/Profile 빌드는 로컬 HTTP 주소를 사용할 수 있습니다. Release 빌드는 환경
설정과 관계없이 운영 Backend 주소인 `https://api.meochuri.xyz`를 사용합니다.
일반 Profile은 `.env.prod`에 지정한 운영 API를, 개발 Profile은 `.env`의 개발 API를
사용합니다.

## 실행

백엔드는 Google과 Apple ID Token의 audience 검증을 위해 제공자별 클라이언트 ID를 사용합니다.

```properties
GOOGLE_SERVER_CLIENT_ID=...
APPLE_CLIENT_ID=...
APPLE_TEAM_ID=...
APPLE_KEY_ID=...
APPLE_PRIVATE_KEY=...
APPLE_CREDENTIAL_ENCRYPTION_ACTIVE_KEY_VERSION=v1
APPLE_CREDENTIAL_ENCRYPTION_KEYS=v1=<BASE64_ENCODED_32_BYTE_KEY>
```

`APPLE_PRIVATE_KEY`에는 Sign in with Apple `.p8` private key를 주입합니다. 실제 키는
저장소에 기록하지 않고 배포 환경의 secret으로 관리합니다. 한 줄 환경변수에서는 줄바꿈을
`\\n`으로 표현할 수 있습니다. Apple credential 암호화 키도 secret으로 관리하며, 키 교체
중에는 `v1=<이전 키>,v2=<현재 키>`처럼 이전 키를 키 링에 유지하고 활성 버전만 변경합니다.

백엔드를 먼저 실행합니다.

```bash
cd backend
./gradlew bootRun
```

앱을 실행합니다.

```bash
flutter pub get
flutter run
```

iOS에서는 Debug Bundle ID `xyz.meochuri.app.dev`와 Release Bundle ID `xyz.meochuri.app`에
각각 Sign in with Apple capability가 필요합니다. Personal Team은 이 capability가 포함된
provisioning profile을 만들 수 없으므로 Apple 로그인 실기기 테스트에는 Apple Developer
Program 팀과 해당 팀에 등록한 App ID가 필요합니다. Xcode의 `Runner` target에서 실제 팀을
선택한 뒤 capability가 포함된 profile로 서명합니다.

VS Code를 사용하는 경우 `.vscode/launch.json`의 실행 구성을 사용할 수 있습니다.

- `Flutter Release - Device`
- `Flutter Debug - Device`
- `Flutter Debug - iOS Simulator`
- `Flutter Crashlytics Test - Device`
- `Flutter Crashlytics Test - Device (Charles)`

Device 실행 구성은 입력한 Mac의 로컬 IP를 `--dart-define`으로 전달합니다.
앞서 설명한 대로 `.env`의 `API_BASE_URL`이 비어 있어야 이 값이 적용됩니다.
Release 구성은 운영 Backend 도메인을 자동으로 사용합니다.

Charles로 Backend 요청을 차단하는 검증에는 `(Charles)` 구성을 선택합니다.
Backend URL에는 `http://<Mac의 LAN IP>:8080`, 프록시 입력에는
`<Mac의 LAN IP>:8888`을 지정합니다. 프록시 포트는 Charles의 HTTP Proxy 설정을 따릅니다.
같은 설정을 CLI에서는 `--dart-define=API_PROXY=<Mac의 LAN IP>:8888`로 전달할 수 있습니다.
미설정·빈 값은 직접 연결이며 릴리스에서는 지정해도 무시합니다. 프록시 장애 시 직접 연결로
우회하지 않습니다. `API_PROXY` 값의 변경·제거에는 재빌드가 필요하며,
Charles의 차단 규칙 활성화·해제는 실행 중에도 가능합니다.

이 설정은 공통 `IoApiClient`를 사용하는 Backend 요청에만 적용됩니다. 광고·Crashlytics의
네이티브 SDK 요청은 iPhone Wi-Fi의 Charles 프록시 설정을 계속 사용합니다. HTTP 로컬
Backend 검증에는 추가 인증서 처리가 필요하지 않습니다. HTTPS 인증서 검증을 우회하지
않으므로 HTTPS Backend의 SSL Proxying은 Dart가 신뢰하는 인증서 구성이 별도로 필요할 수
있습니다. Charles 캡처에는 인증 헤더가 포함될 수 있으므로 원문을 공유하지 않습니다.

앱은 세로 모드 사용을 기준으로 작성되어 있습니다.

## 모니터링

Backend와 Batch의 `/actuator/prometheus`는 원본 지표 endpoint이며 Prometheus UI가
아닙니다. 지표 수집과 조회를 위해서는 애플리케이션과 별도의 Prometheus 서버를
설치·실행해야 하며, 기본 UI 주소는 `http://localhost:9090`입니다. Grafana를 사용할
경우 실행 중인 Prometheus 서버를 datasource로 연결합니다.

실행과 연결 절차는
[Prometheus·Grafana 운영 접속 가이드](docs/mvp/food-search-history/monitoring-access-guide.md)를
참고합니다.

## iOS Firebase와 Crashlytics

iOS는 빌드 모드에 따라 Firebase 프로젝트를 구분합니다.

| 빌드 | Firebase 환경 |
| --- | --- |
| Debug | 개발 |
| Profile / Release | 운영 |
| `crashlyticsTest` flavor | 개발 |
| Release + `ENABLE_INTERNAL_CRASH_TEST=true` | 운영 (내부 전용 충돌 메뉴) |

운영 Bundle ID를 유지한 내부 전용 TestFlight Archive 생성은
`bash scripts/build-internal-testflight.sh <미사용 빌드 번호>`로 실행합니다.
내부 옵션은 Firebase·Backend를 바꾸지 않으며 IPA 업로드는 자동 실행하지 않습니다.
필수 내부 배포 제한, 실제 업데이트 검증과 일반 출시 빌드 분리 절차는
[내부 TestFlight 충돌 검증](docs/privacy/internal-testflight-crash-verification.md)을 참고합니다.

`Flutter Crashlytics Test - Device`는 개발 Firebase 프로젝트에서 강제 충돌
수집을 확인하기 위한 Profile 구성입니다. 일반 앱 기능 확인에는 Debug 구성을
사용합니다. Android에서는 현재 Crashlytics를 초기화하지 않습니다.

`crashlyticsTest` Scheme의 Run 설정은 Flutter 실기기 실행에 필요한 LLDB
(`Debug executable` 활성화)를 유지합니다. 광고 로그 검증은 VS Code 실행 연결을 유지한
상태에서 진행합니다. 강제 충돌 검증은 설치 후 실행 연결을 종료하고 iPhone 홈 화면에서
앱을 다시 열어 디버거가 없는 상태에서 진행합니다. Crashlytics 테스트를 위해 Scheme의
디버거 설정을 끄면 Flutter 실행 단계에서 오류가 발생할 수 있습니다.

Crashlytics 자동 수집은 항상 비활성화하며, 서버 동의 복원 후 이전 실행의 보고서만
명시적으로 전송하거나 삭제합니다. 이전 실행이 동의 상태를 유지했고 현재도 동의한 경우에만
전송합니다. 게스트·철회·로그아웃을 거쳤거나 동의 조회에 실패한 실행은 전송 대상에서 제외합니다.
처음 동의하거나 재동의했다면 앱을 한 번 재실행한 뒤 강제 충돌을 시험하고 다시 실행하여
수신을 확인합니다. 동의 전후가 섞인 실행의 보고서는 보수적으로 폐기됩니다.
SDK가 이미 전송 처리한 보고서의 취소와 이전 자동 수집 설정이 남은 설치의 첫 전환 실행은
보장 범위가 아닙니다. 상세 범위와 실기기 재검증은
[스토어 신고 점검표](docs/privacy/store-data-disclosure.md)를 참고합니다.

iOS 실기기에서 앱을 완전히 종료한 뒤 홈 화면에서 다시 여는 검증에는 Profile 빌드가 필요합니다.
Debug 앱은 이 방식의 재실행이 제한됩니다. 개발 앱 ID·Firebase와 로컬 Backend를 유지하는
실행 명령은 [음식 이미지 기기 검증](docs/food-image-device-verification.md)을 참고합니다.

광고는 Debug/Profile에서 Google 테스트 광고 단위를 사용합니다. iOS Release는
운영 광고 단위를 사용하고 Android는 현재 Release에서도 테스트 광고 단위를
사용합니다.

## 테스트

```bash
flutter analyze
flutter test
```

서버 모듈 전체의 테스트, 커버리지 기준과 Javadoc을 함께 검증할 때:

```bash
./scripts/verify-server.sh
```

## 기여

Pull request 제목, 본문 작성과 병합 규칙은 [기여 가이드](CONTRIBUTING.md)를 참고합니다. 새 Pull request에는 저장소의 기본 템플릿이 자동으로 적용됩니다.

### JaCoCo 커버리지

Java 모듈(`backend`, `batch`, `common-module`)은 JaCoCo로 테스트 커버리지 리포트를 생성합니다. 각 모듈의 `test` task가 끝나면 `jacocoTestReport`가 자동으로 실행되어 HTML/XML 리포트를 만듭니다.

```bash
cd backend
./gradlew test jacocoTestReport

cd ../batch
./gradlew test jacocoTestReport

cd ../common-module
./gradlew test jacocoTestReport
```

리포트 위치:

- `backend/build/reports/jacoco/test/html/index.html`
- `batch/build/reports/jacoco/test/html/index.html`
- `common-module/build/reports/jacoco/test/html/index.html`

커버리지 산정에서는 애플리케이션 시작 클래스, 설정/프로퍼티, DTO/record/request/response, JPA 엔티티/domain/repository, QueryDSL 생성 클래스 등 단순 구조 또는 프레임워크 연결 성격의 코드를 제외합니다. `batch`는 추가로 scheduler/launcher/runner와 YouTube client adapter를 제외하고 서비스 로직 중심으로 측정합니다.

현재 커버리지 실패 기준은 `common-module`의 `check` task에만 적용되어 있으며, 라인 커버리지 최소 기준은 `80%`입니다.

```bash
./backend/gradlew -p common-module check
```

## 로그

백엔드와 배치는 루트 `logs/` 디렉터리 아래에 파일 로그를 남깁니다.

- API 서버: `logs/backend/recommend-food-backend.log`
- 배치: `logs/batch/recommend-food-batch.log`

API 서버는 요청마다 `X-Request-Id`를 응답 헤더로 반환하고, 같은 값이 로그 MDC의 `requestId`에 기록됩니다. 클라이언트가 `X-Request-Id` 요청 헤더를 전달하면 해당 값을 재사용하고, 없거나 안전하지 않은 값이면 서버가 새 UUID를 생성합니다.

API access log는 요청 시작과 완료 시점에 각각 출력됩니다. 완료 로그에는 HTTP method, URI, status, 처리 시간, client IP, user-agent가 포함됩니다. 인증 토큰, request body, email, SSO external ID 같은 민감한 값은 로그에 남기지 않습니다.

## 관련 문서

- Flutter 앱: [docs/app/README.md](docs/app/README.md)
- API 명세: [docs/api/README.md](docs/api/README.md)
- 개인정보 및 동의 정책: [docs/privacy/README.md](docs/privacy/README.md)
- Repository 인덱스 추적성: [docs/database/repository-index-traceability.md](docs/database/repository-index-traceability.md)
- AWS CLI와 CloudShell 사용: [docs/aws-cli-setup.md](docs/aws-cli-setup.md)
- AWS IAM 정책 목록: [docs/aws-iam-policies.md](docs/aws-iam-policies.md)
- EC2 서버 배포: [docs/server-deployment-pipeline.md](docs/server-deployment-pipeline.md)
- 백엔드: [backend/README.md](backend/README.md)
- 배치: [batch/README.md](batch/README.md)

## 개발 메모

- API 응답의 음식 분류 필드는 `cuisineType`을 사용합니다.
- API 응답에는 음식 영문명 `englishName`을 노출하지 않습니다.
- 음식 이미지 URL은 Backend의 필수 설정 `FOOD_IMAGES_BASE_URL`을 결합한 절대 URL을 사용합니다.
- 로컬 PNG 원본을 유지하고 개발·운영 공용 S3의 WebP만 제공합니다. PNG fallback 설정은 없습니다. [경량화 절차](docs/food-image-optimization.md)
- 추천 화면은 현재 이미지 로딩 후 다음 두 이미지를 순서대로 사전 로딩합니다. 빠른 이동·추천 갱신 시 대기 요청을 교체하며, 이미지 경량화와 디스크 캐시는 별도 작업입니다.
- Access Token은 메모리, Refresh Token과 인증 기기 ID는 OS 보안 저장소에 보관합니다.
- `.env`, 로그, 빌드 산출물, `artifacts/`와 로컬 에이전트 메모는 Git에 포함하지 않습니다.
