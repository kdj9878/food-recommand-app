# Recommend Food App

음식 추천 Flutter 앱입니다. Spring Boot 백엔드와 Spring Batch 수집 서버를 함께 사용합니다.

## 구성

| 경로 | 역할 |
| --- | --- |
| `lib/` | Flutter 앱 소스 |
| `assets/images/logo/` | 앱 로고 이미지 |
| `.env` | 앱 실행 설정. Flutter asset으로 포함됨 |
| `backend/` | 음식 추천 API 서버 |
| `batch/` | YouTube 먹방 영상 수집/정리 배치 |
| `common-module/` | 백엔드와 배치가 공유하는 JPA 엔티티 |
| `seed/` | 음식/AI 레시피 시드 JSON |

## 주요 기능

- 음식 추천 목록 조회
- 요리 유형, 카테고리 조건 기반 추천
- 음식 이름, 요리 유형, 카테고리, 태그 기반 검색
- 음식 상세, AI 레시피, 먹방 영상 조회
- Google SSO 로그인/회원가입
- 음식 좋아요
- 회원 추천 조건 설정
- 버그 리포트 제출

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

루트 `.env` 파일을 사용합니다. 이 파일은 Flutter asset으로 등록되어 앱에서 읽습니다.

```properties
GOOGLE_CLIENT_ID=...
GOOGLE_SERVER_CLIENT_ID=...
API_BASE_URL=http://localhost:8080
```

실행 환경별 `API_BASE_URL` 예시:

```properties
# iOS Simulator
API_BASE_URL=http://localhost:8080

# Android Emulator
API_BASE_URL=http://10.0.2.2:8080

# 실기기
API_BASE_URL=http://<Mac-IP>:8080
```

## 실행

백엔드는 Google ID Token의 audience 검증을 위해 앱의 서버 클라이언트 ID와 같은 값을 사용합니다.

```properties
GOOGLE_SERVER_CLIENT_ID=...
```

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

VS Code를 사용하는 경우 `.vscode/launch.json`의 실행 구성을 사용할 수 있습니다.

- `Flutter Debug - Device`
- `Flutter Debug - Android Emulator`
- `Flutter Debug - iOS Simulator`

앱은 세로 모드 사용을 기준으로 작성되어 있습니다.

## 테스트

```bash
flutter analyze
flutter test
```

백엔드와 배치까지 함께 확인할 때:

```bash
cd backend
./gradlew test

cd ../batch
./gradlew test
```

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
cd common-module
./gradlew check
```

## 로그

백엔드와 배치는 루트 `logs/` 디렉터리 아래에 파일 로그를 남깁니다.

- API 서버: `logs/backend/recommend-food-backend.log`
- 배치: `logs/batch/recommend-food-batch.log`

API 서버는 요청마다 `X-Request-Id`를 응답 헤더로 반환하고, 같은 값이 로그 MDC의 `requestId`에 기록됩니다. 클라이언트가 `X-Request-Id` 요청 헤더를 전달하면 해당 값을 재사용하고, 없거나 안전하지 않은 값이면 서버가 새 UUID를 생성합니다.

API access log는 요청 시작과 완료 시점에 각각 출력됩니다. 완료 로그에는 HTTP method, URI, status, 처리 시간, client IP, user-agent가 포함됩니다. 인증 토큰, request body, email, SSO external ID 같은 민감한 값은 로그에 남기지 않습니다.

## 관련 문서

- 백엔드: [backend/README.md](backend/README.md)
- 배치: [batch/README.md](batch/README.md)

## 개발 메모

- API 응답의 음식 분류 필드는 `cuisineType`을 사용합니다.
- 음식 이미지 URL은 백엔드가 제공하는 `/assets/images/foods/` 경로를 사용합니다.
- `.env`, 로그, 빌드 산출물, 로컬 에이전트 메모는 Git에 포함하지 않습니다.
