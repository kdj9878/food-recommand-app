# Recommend Food Backend

Spring Modulith 기반 모듈러 모놀리스 백엔드입니다.

## 실행

```bash
JAVA_HOME=/opt/homebrew/Cellar/openjdk@21/21.0.8/libexec/openjdk.jdk/Contents/Home GRADLE_USER_HOME=.gradle gradle bootRun
```

기본 포트는 `8080`입니다.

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

`.env`는 Git 추적에서 제외됩니다. 앞으로 민감한 접속 정보나 토큰은 이 파일에 추가합니다.

## 테스트

```bash
JAVA_HOME=/opt/homebrew/Cellar/openjdk@21/21.0.8/libexec/openjdk.jdk/Contents/Home GRADLE_USER_HOME=.gradle gradle test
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

현재 저장소는 인메모리 목 데이터를 사용합니다. 추후 DB와 인증을 붙일 때 각 모듈의 `internal` 패키지 안에서 구현을 교체하고, 다른 모듈에는 공개 API만 노출하는 구조를 유지합니다.

`spring.jpa.hibernate.ddl-auto=create-drop` 설정으로 앱 시작 시 JPA 엔티티 기반 테이블이 생성되고, 앱 종료 시 삭제됩니다. 현재 API 응답은 아직 인메모리 목 데이터를 사용하지만, 각 모듈의 `internal` 패키지에 테이블 생성을 위한 엔티티가 준비되어 있습니다.
