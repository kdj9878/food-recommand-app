# Recommend Food Backend

Spring Modulith 기반 모듈러 모놀리스 백엔드입니다.

## 실행

`.env` 파일을 먼저 준비합니다. `application.yml`의 `spring.config.import`가 루트 실행 시 `backend/.env`, `backend` 디렉터리 실행 시 `.env`를 읽습니다. 같은 이름의 실제 환경변수가 있으면 환경변수가 우선합니다.

```bash
cd backend
./gradlew bootRun
```

기본 포트는 `8080`입니다.

디버깅 모드로 실행할 때는 다음 명령을 사용합니다.

```bash
cd backend
./gradlew bootRun --debug-jvm
```

디버거는 기본적으로 `localhost:5005`에 attach하면 됩니다.

## 데이터베이스

MySQL을 사용합니다.

- 데이터베이스 이름: `food-recommand-service`
- 기본 URL: `jdbc:mysql://localhost:3306/food-recommand-service`
- 접속 정보 파일: `.env`

로컬 MySQL에 데이터베이스를 먼저 생성해 주세요.

```sql
CREATE DATABASE `food-recommand-service`
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_unicode_ci;
```

`.env` 예시:

```properties
DB_URL=jdbc:mysql://localhost:3306/food-recommand-service?serverTimezone=Asia/Seoul&characterEncoding=UTF-8
DB_USERNAME=root
DB_PASSWORD=
```

`.env`는 Git 추적에서 제외됩니다. 앞으로 민감한 접속 정보나 토큰은 이 파일에 추가합니다. `.env`나 환경변수에 DB 접속 정보가 없으면 애플리케이션은 시작하지 않습니다.

IDE에서 직접 실행할 때는 `src/main/resources/application.yml`이 실행 클래스패스에 복사되어 있어야 합니다. Gradle `bootRun`은 이 과정을 자동으로 수행합니다.

## 테스트

```bash
cd backend
./gradlew test
```

`ModulithStructureTest`에서 Spring Modulith 모듈 경계를 검증합니다.

## 모듈

- `food`: 추천 음식, 먹방 영상, AI 레시피 데이터 제공
- `likes`: 좋아요 한 음식 목록 조회/삭제/전체 삭제
- `bugreport`: 버그 리포트 제출
- `member`: 회원 프로필 조회/변경
- `settings`: 추천받을 음식의 나라/카테고리 옵션 제공

## API 초안

- `GET /api/foods/recommendations?limit=10`
- `GET /api/me/liked-foods`
- `DELETE /api/me/liked-foods/{foodId}`
- `DELETE /api/me/liked-foods`
- `POST /api/bug-reports`
- `GET /api/me/profile`
- `PATCH /api/me/profile`
- `GET /api/settings/recommendation-options`

현재 `food`, `likes`는 JPA repository 기반으로 동작합니다. 공통 음식/먹방 영상 엔티티는 루트의 `common-domain` 모듈에서 공유합니다.

`spring.jpa.hibernate.ddl-auto=update` 설정으로 개발 중 엔티티 기반 테이블 변경을 반영합니다.
