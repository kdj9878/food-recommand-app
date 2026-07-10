# Recommend Food Backend

음식 추천 앱을 지원하는 Spring Boot 백엔드입니다. Spring Modulith 기반 모듈러 모놀리스로 구성되어 있으며, 음식/먹방 영상/회원/좋아요/버그 리포트 API를 제공합니다.

## 기술 스택

- Java 21
- Spring Boot 3.4.5
- Spring Modulith 1.3.5
- Spring Data JPA
- MySQL 8.x
- Gradle

## 실행

`backend/.env` 또는 환경변수를 먼저 준비합니다. `application.yml`의 `spring.config.import`가 루트 실행 시 `backend/.env`, `backend` 디렉터리 실행 시 `.env`를 읽습니다. 같은 이름의 실제 환경변수가 있으면 환경변수가 우선합니다.

```properties
DB_URL=jdbc:mysql://localhost:3306/food-recommend-service?serverTimezone=Asia/Seoul&characterEncoding=UTF-8
DB_USERNAME=root
DB_PASSWORD=
JWT_SECRET=...
FOOD_IMAGES_DIRECTORY=../assets/images/foods
```

실행:

```bash
cd backend
./gradlew bootRun
```

기본 포트는 `8080`입니다.

디버깅 모드:

```bash
cd backend
./gradlew bootRun --debug-jvm
```

디버거는 기본적으로 `localhost:5005`에 attach합니다.

## 데이터베이스

MySQL을 사용합니다.

```sql
CREATE DATABASE `food-recommend-service`
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_unicode_ci;
```

개발 환경은 `spring.jpa.hibernate.ddl-auto=update`로 엔티티 변경을 반영합니다. 운영에 가까운 환경에서는 별도 마이그레이션 SQL로 변경을 관리하는 편이 안전합니다.

주요 테이블:

- `foods`: 음식 기본 정보. 음식 분류는 `cuisine_type` 컬럼 사용
- `food_cuisine_type_options`: 요리 유형 옵션
- `food_category_options`: 음식 카테고리 옵션
- `food_tag_options`: 검색 태그 옵션
- `mukbang_videos`: 음식별 먹방 영상
- `member_profiles`: 회원 프로필
- `member_recommendation_cuisine_types`: 회원 추천 요리 유형 조건
- `member_recommendation_categories`: 회원 추천 카테고리 조건
- `liked_foods`: 좋아요 음식
- `bug_reports`: 버그 리포트

공통 음식/먹방 영상/AI 레시피 엔티티는 루트의 `common-module`에서 공유합니다.

## 정적 이미지

음식 이미지는 기본적으로 `/assets/images/foods/` URL 경로로 제공합니다.

설정:

```yaml
app:
  assets:
    food-images-directory: ${FOOD_IMAGES_DIRECTORY:assets/images/foods}
    food-images-url-path: /assets/images/foods/
```

음식 이미지 파일명은 음식 영문명 기반 URL-safe slug를 사용합니다.

## 주요 API

### 음식

- `GET /api/foods/recommendation-options`
- `GET /api/foods/search-options`
- `GET /api/foods/recommendations?limit=10&cuisineTypeCodes=KR&categoryCodes=MEAT`
- `GET /api/foods/search?query=김치&cuisineTypeCodes=KR&categoryCodes=SOUP&tagCodes=SPICY`
- `GET /api/foods/{foodId}`
- `GET /api/foods/{foodId}/mukbang-videos?sort=latest&page=0&size=10`

음식 API는 `country` 대신 `cuisineType`, `cuisineTypes`, `cuisineTypeCodes` 명칭을 사용합니다.

### 회원/인증

- `POST /api/auth/sso/{provider}/login`
- `POST /api/auth/sso/{provider}/signup`
- `DELETE /api/auth/sso/{provider}/me`
- `PATCH /api/me/profile`
- `POST /api/me/profile/recommendation-preferences`
- `PATCH /api/me/profile/recommendation-preferences`

### 좋아요

- `GET /api/me/liked-foods`
- `POST /api/me/liked-foods/{foodId}`
- `DELETE /api/me/liked-foods/{foodId}`

### 버그 리포트

- `POST /api/bug-reports`

## 모듈

- `food`: 추천 음식, 검색, 상세, 먹방 영상, AI 레시피, 요리 유형/카테고리/태그 옵션
- `likes`: 좋아요 음식 조회/등록/삭제
- `bugreport`: 버그 리포트 제출
- `member`: SSO 인증, 회원 프로필, 추천 선호도
- `settings`: 앱 설정

`ModulithStructureTest`에서 Spring Modulith 모듈 경계를 검증합니다.

## 테스트

```bash
cd backend
./gradlew test
```

JaCoCo 커버리지 리포트:

```bash
cd backend
./gradlew test jacocoTestReport
```

HTML 리포트는 `backend/build/reports/jacoco/test/html/index.html`에서 확인합니다. `test` task 이후 `jacocoTestReport`가 자동 실행되도록 설정되어 있어 일반 테스트 실행만으로도 리포트가 갱신됩니다.

커버리지 산정에서는 애플리케이션 시작 클래스, 설정/프로퍼티, DTO/record/request/response, JPA entity/domain/repository, QueryDSL 생성 클래스 등을 제외합니다.

## 개발 메모

- API에는 음식 영문명 `englishName`을 노출하지 않습니다. 영문명은 DB 내부 값과 이미지 URL 생성에 사용합니다.
- 요리 유형 옵션 코드는 `KR`, `JP`, `CN`, `WEST`, `SEA`, `MX` 같은 코드 값을 사용합니다.
- `.env`는 Git 추적에서 제외됩니다.
