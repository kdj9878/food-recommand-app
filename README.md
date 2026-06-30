# Recommend Food App

음식 추천 Flutter 앱과 이를 지원하는 Spring 백엔드, YouTube 먹방 영상 수집 배치 서버로 구성된 프로젝트입니다.

## 프로젝트 구성

| 경로 | 역할 |
| --- | --- |
| `lib/` | Flutter 앱 소스 |
| `backend/` | 추천 음식 API를 제공하는 Spring Boot 백엔드 |
| `batch/` | YouTube 먹방 영상을 수집해 DB에 저장하는 Spring Batch 애플리케이션 |
| `common-domain/` | 백엔드와 배치가 공유하는 JPA 엔티티 모듈 |
| `assets/images/foods/` | 백엔드가 정적 파일로 제공하는 음식 이미지 디렉터리 |
| `seed/food-category-seed.json` | 배치 수집 대상 음식/카테고리 seed |
| `logs/batch/` | 배치 애플리케이션 rolling log 저장 위치 |

## 사전 준비

- Flutter SDK
- JDK 21
- MySQL
- YouTube Data API key, 배치 수집을 실행할 때 필요

로컬 MySQL에 데이터베이스를 생성합니다.

```sql
CREATE DATABASE `food-recommend-service`
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_unicode_ci;
```

백엔드와 배치 각각 `.env` 파일을 사용합니다. 실제 환경변수가 있으면 `.env`보다 우선합니다.

Flutter 앱의 Google 로그인 설정도 루트 `.env` 파일을 사용합니다.

`.env`

```properties
GOOGLE_CLIENT_ID=...
GOOGLE_SERVER_CLIENT_ID=...
API_BASE_URL=http://localhost:8080
```

`backend/.env`

```properties
DB_URL=jdbc:mysql://localhost:3306/food-recommend-service?serverTimezone=Asia/Seoul&characterEncoding=UTF-8
DB_USERNAME=root
DB_PASSWORD=
```

`batch/.env`

```properties
DB_URL=jdbc:mysql://localhost:3306/food-recommend-service?serverTimezone=Asia/Seoul&characterEncoding=UTF-8
DB_USERNAME=root
DB_PASSWORD=
YOUTUBE_API_KEY=...
```

## 백엔드 실행

백엔드는 기본적으로 `8080` 포트에서 실행됩니다.

```bash
cd backend
./gradlew bootRun
```

음식 이미지는 `assets/images/foods/` 디렉터리를 백엔드가 `/assets/images/foods/` 경로로 제공합니다. 경로는 `backend/src/main/resources/application.yml`의 `app.assets.food-images-directory`, `app.assets.food-images-url-path`로 조정할 수 있습니다.

## Flutter 앱 실행

백엔드를 먼저 실행한 뒤 Flutter 앱을 실행합니다.

```bash
flutter pub get
flutter run
```

Android Emulator는 호스트 머신 접근 주소가 다릅니다.

```bash
API_BASE_URL=http://10.0.2.2:8080
```

실기기에서 실행할 때는 같은 네트워크에 있는 Mac의 IP를 사용합니다.

```bash
API_BASE_URL=http://<Mac-IP>:8080
```

VS Code에서는 `.vscode/launch.json`의 설정을 사용할 수 있습니다.

- `Flutter Debug - Device`
- `Flutter Debug - Android Emulator`
- `Flutter Debug - iOS Simulator`

앱은 세로 모드만 사용하도록 설정되어 있습니다.

## 테스트

백엔드:

```bash
cd backend
./gradlew test
```

배치:

```bash
cd batch
./gradlew test
```

Flutter:

```bash
flutter analyze
flutter test
```

## 개발 메모

- 배치의 자세한 설정과 실행 정책은 `batch/README.md`를 참고합니다.
- `common-domain`의 엔티티는 백엔드와 배치가 함께 사용하므로 변경 시 두 프로젝트의 빌드를 모두 확인합니다.
- `.env`, 로그, 빌드 산출물은 Git에 포함하지 않습니다.
