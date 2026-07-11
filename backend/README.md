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
SPRING_PROFILES_ACTIVE=prod
```

운영 환경에서는 `SPRING_PROFILES_ACTIVE=prod`를 지정합니다. `prod` 프로파일은
`application-prod.yml`을 추가로 로드하며, Hibernate의 `ddl-auto`를 `validate`로
설정합니다. 따라서 애플리케이션이 운영 DB 스키마를 자동으로 변경하지 않고,
엔티티와 스키마가 일치하지 않으면 기동에 실패합니다. 운영 스키마 변경은
애플리케이션 실행 전에 별도 마이그레이션으로 반영해야 합니다.

로컬 개발에서는 이 환경변수를 생략하며 기본값인 `ddl-auto=update`를 사용합니다.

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

## 로그

API 서버는 파일 로그를 `../logs/backend/recommend-food-backend.log`에 남깁니다. 로그 파일은 날짜와 크기 기준으로 롤링됩니다.

```bash
cd /Users/dongjun/recommand-food-app/backend
mkdir -p ../logs/backend
./gradlew bootRun
```

로그 확인:

```bash
tail -f /Users/dongjun/recommand-food-app/logs/backend/recommend-food-backend.log
```

### Request ID와 Access Log

모든 API 요청은 `ApiAccessLogFilter`를 거치며 요청 추적용 request id를 갖습니다.

- 요청 헤더 `X-Request-Id`가 있으면 해당 값을 재사용
- 값이 없거나 공백, 줄 바꿈 포함, 길이 초과 등 안전하지 않은 값이면 서버가 UUID 생성
- 결정된 request id는 응답 헤더 `X-Request-Id`로 반환
- 같은 요청에서 발생한 애플리케이션 로그에는 MDC 값 `requestId`가 함께 출력

access log는 요청 시작과 완료 시점에 각각 출력합니다.

```text
API request started. requestId=..., method=GET, uri=/api/foods/search, clientIp=..., userAgent=...
API request completed. requestId=..., method=GET, uri=/api/foods/search, status=200, durationMs=..., clientIp=..., userAgent=...
```

로그 패턴에는 `requestId`가 포함됩니다.

```yaml
logging:
  pattern:
    level: "%5p [requestId:%X{requestId:-}]"
```

### 애플리케이션 로그 정책

- `ERROR`: 처리되지 않은 서버 예외, JWT 발급/서명 실패
- `WARN`: 기존 회원이 signup 경로에서 발견되는 비정상 상태, 인증 실패, 좋아요 데이터 정합성 이상
- `INFO`: 회원 생성/수정/삭제, 추천 선호도 변경, 좋아요 추가/삭제, 버그 제보 접수
- `DEBUG`: 음식 추천/검색/먹방 조회 결과 수, 중복 좋아요 무시, 유효하지 않은 먹방 정렬값 fallback

민감 정보는 로그에 남기지 않습니다. 특히 `Authorization` 헤더, JWT, idToken, request body 전문, email, SSO external ID, 사용자 이름/생년 정보는 기록 대상에서 제외합니다.

개발 기본 설정은 Hibernate SQL 로그를 출력합니다. `SPRING_PROFILES_ACTIVE=prod`로 실행하면 `application-prod.yml`이 SQL 로그와 바인딩 파라미터 로그를 `OFF`로 덮어써서 운영 로그에 쿼리와 파라미터 값이 남지 않도록 합니다.

## 데이터베이스

MySQL을 사용합니다.

```sql
CREATE DATABASE `food-recommend-service`
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_unicode_ci;
```

개발 환경은 `spring.jpa.hibernate.ddl-auto=update`로 엔티티 변경을 반영합니다. 운영 환경은 `SPRING_PROFILES_ACTIVE=prod`를 지정하여 `ddl-auto=validate`를 사용하고, 별도 마이그레이션으로 스키마 변경을 관리합니다.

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
- `GET /api/me/profile`
- `PATCH /api/me/profile`
- `GET /api/me/profile/recommendation-preferences`
- `PATCH /api/me/profile/recommendation-preferences`
- `DELETE /api/me`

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
