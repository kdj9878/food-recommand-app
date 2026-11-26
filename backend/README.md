# Recommend Food Backend

음식 추천 앱을 지원하는 Spring Boot 백엔드입니다. Spring Modulith 기반 모듈러 모놀리스로 구성되어 있으며, 음식/먹방 영상/회원/좋아요와 음식 검색 이력 기능을 제공합니다.

업데이트 내역은 독립적인 `updates` 모듈의 인증 없는 `GET /api/updates`로 제공합니다.
앱 출시·서버 기능 개선·음식 추가를 함께 등록할 수 있으며 앱 버전은 선택입니다.
공개 시각이 지난 항목을 최신순 커서 페이지로 제공하며, 상세 변경도 목록에 포함합니다.
이 API는 최소 앱 버전 검사에서도 제외합니다.
[API 계약](../docs/api/updates/get-updates.md)과
[V10·V11 마이그레이션·등록 절차](../docs/database/service-updates.md)를 참고합니다.
V11 데이터 마이그레이션으로 1.0.0~1.0.2의 기존 주요 변경도 함께 등록합니다.
초기 내역의 날짜는 스토어 출시일과 구분한 내역 공개일입니다.

앱 버전 정책은 인증 없는 `GET /api/app/version-policy?platform=ios|android`로 제공합니다.
플랫폼별 최신·최소 지원 버전과 스토어 주소를 배포 환경에서 관리하며, 기본값은 비활성입니다.
`APP_VERSION_<IOS|ANDROID>_ENFORCE_API_VERSION`을 활성화하면 보호 경로에서
`X-App-Platform`, `X-App-Version` 헤더를 검사해 구버전 요청을 기존 오류 형식의 HTTP 426으로 거부합니다.
변수 목록, 경로별 차단, 스토어 공개 후 활성화와 롤백 절차는
[앱 버전 정책 API](../docs/api/common/get-app-version-policy.md)를 참고합니다.

추천 API는 `excludedFoodIds`(양수 ID 최대 30개)로 최근 추천 음식 제외를 지원합니다.
공통·개인화 추천 모두 최근 목록에 없는 음식을 우선 배치하며, 부족한 자리만 최근 음식으로 채웁니다.
요리 유형·카테고리 조건에 맞는 음식이 충분하면 `limit`개를 유지하고 부족하면 해당 음식을 전부 반환합니다.
메인화면의 `limit`은 10이므로 설정에 맞는 음식이 10개 이상이면 10개, 미만이면 전부 표시합니다.
각 그룹 안에서는 기존 추천 순서를 유지하며 노출 기록은 보충 후 최종 목록을 기준으로 생성합니다.
상세 계약은 [추천 API 문서](../docs/api/food/get-recommendations.md)를 참고합니다.

## 기술 스택

- Java 21
- Spring Boot 3.4.5
- Spring Modulith 1.3.5
- Spring Data JPA
- Spring Data Redis
- MySQL 8.x
- Redis 7.x
- Gradle

## 실행

`backend/.env` 또는 환경변수를 먼저 준비합니다. `application.yml`의 `spring.config.import`가 루트 실행 시 `backend/.env`, `backend` 디렉터리 실행 시 `.env`를 읽습니다. 같은 이름의 실제 환경변수가 있으면 환경변수가 우선합니다.

EC2 운영 배포는 [Secrets Manager·KMS 설정](../docs/application-secrets-manager.md)을 사용합니다.
EC2 역할이 배포 시 설정을 조회해 컨테이너 환경변수로 전달하며 로컬 `.env`는 그대로 유지합니다.

```properties
DB_URL=jdbc:mysql://localhost:3306/food-recommend-service?serverTimezone=Asia/Seoul&characterEncoding=UTF-8
DB_USERNAME=root
DB_PASSWORD=
JWT_SECRET=...
APPLE_CLIENT_ID=<IOS_BUNDLE_ID>
APPLE_TEAM_ID=<APPLE_DEVELOPER_TEAM_ID>
APPLE_KEY_ID=<APPLE_SIGN_IN_KEY_ID>
APPLE_PRIVATE_KEY=<APPLE_SIGN_IN_PRIVATE_KEY_PEM>
APPLE_CREDENTIAL_ENCRYPTION_ACTIVE_KEY_VERSION=v1
APPLE_CREDENTIAL_ENCRYPTION_KEYS=v1=<BASE64_ENCODED_32_BYTE_KEY>
FOOD_IMAGES_BASE_URL=<CLOUDFRONT_HTTPS_ORIGIN>
REDIS_HOST=localhost
REDIS_PORT=6379
REDIS_PASSWORD=
FOOD_SEARCH_DUPLICATE_TTL=5m
HISTORY_USAGE_CONSENT_POLICY_VERSION=2026-09-01
SPRING_PROFILES_ACTIVE=local
```

`APPLE_CREDENTIAL_ENCRYPTION_KEYS`는 쉼표로 구분한 `version=base64Key` 형식이며 각 키는
Base64 디코딩 결과가 정확히 32바이트여야 합니다. 키 교체 시 이전 버전을 즉시 제거하지 말고
기존 credential을 새 키로 다시 암호화한 뒤 제거합니다.

Apple 로그인을 잘못 구성한 상태로 인증 요청을 받지 않도록 `APPLE_CLIENT_ID`,
`APPLE_TEAM_ID`, `APPLE_KEY_ID`, `APPLE_PRIVATE_KEY`가 비어 있으면 Backend 기동에 실패하며
콘솔과 애플리케이션 로그에 누락된 설정 이름을 표시합니다.

Apple 회원 탈퇴 시 Backend는 credential 암호문을 같은 트랜잭션에서 철회 outbox로 옮깁니다.
Apple API 호출과 재시도는 Batch의 `appleTokenRevocationJob`이 담당합니다.

공통 설정은 `application.yml`, 로컬 개발 설정은 `application-local.yml`,
운영 설정은 `application-prod.yml`에 분리되어 있습니다. 환경별 설정이
누락되지 않도록 실행 시 `SPRING_PROFILES_ACTIVE`를 반드시 지정합니다.

운영 환경은 `SPRING_PROFILES_ACTIVE=prod`를 사용합니다. `prod` 프로파일은
Hibernate의 `ddl-auto`를 `validate`로 설정합니다. 따라서 애플리케이션이
운영 DB 스키마를 자동으로 변경하지 않고, 엔티티와 스키마가 일치하지
않으면 기동에 실패합니다. 운영 스키마 변경은 애플리케이션 실행 전에
별도 마이그레이션으로 반영해야 합니다.
로컬 DBeaver에서 운영 DB를 조회해야 한다면
[`운영 DB 접속 가이드`](../docs/database/production-db-access.md)를 따릅니다.
검색 이력 스키마의 생성·검증·배포 순서는
[`docs/database/search-history-migration-deployment.md`](../docs/database/search-history-migration-deployment.md)를 따릅니다.

로컬 개발은 `SPRING_PROFILES_ACTIVE=local`로 실행하며
`ddl-auto=update`와 애플리케이션 DEBUG 로그를 사용합니다.

`/actuator/prometheus`는 Prometheus가 수집할 원본 지표만 제공하며 UI를 제공하지
않습니다. 지표 검색과 그래프를 사용하려면 애플리케이션과 별도로 Prometheus 서버를
설치·실행한 뒤 기본 주소인 `http://localhost:9090`에 접속해야 합니다. Grafana
대시보드는 Prometheus 서버를 datasource로 연결해 사용합니다.

운영 Nginx는 `/actuator/health`만 외부에 허용하고, 메트릭을 포함한 나머지
`/actuator` 경로는 `404`로 차단합니다. 운영 Prometheus는 공개 API 도메인 대신
동일 Docker 네트워크의 `backend:8080`에서 지표를 수집해야 합니다.

Prometheus 서버 기동, target 등록과 Grafana 대시보드 연결 방법은
[Prometheus·Grafana 운영 접속 가이드](../docs/mvp/food-search-history/monitoring-access-guide.md)를
참고합니다.

검색 이력 API를 사용하려면 Redis가 필요합니다. 기본 연결 주소는 `localhost:6379`이며,
Redis 장애 시 검색 이력은 중복 판정을 생략하고 DB에 한 번 저장하는 방식으로 fallback합니다.
검색 선호도 조회는 Redis 캐시를 우선 사용하며, cache miss나 Redis 장애 시 DB에 저장된
집계 결과로 복구합니다. 검색 선호도 캐시 TTL의 기본값은 30분입니다.

실행:

```bash
cd backend
SPRING_PROFILES_ACTIVE=local ./gradlew bootRun
```

기본 포트는 `8080`입니다.

디버깅 모드:

```bash
cd backend
SPRING_PROFILES_ACTIVE=local ./gradlew bootRun --debug-jvm
```

디버거는 기본적으로 `localhost:5005`에 attach합니다.

## 로그

API 서버는 파일 로그를 `../logs/backend/recommend-food-backend.log`에 남깁니다. 로그 파일은 날짜와 크기 기준으로 롤링됩니다.

```bash
cd /Users/dongjun/recommand-food-app/backend
mkdir -p ../logs/backend
SPRING_PROFILES_ACTIVE=local ./gradlew bootRun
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
- `INFO`: 회원 생성/수정/삭제, 추천 선호도 변경, 좋아요 추가/삭제
- `DEBUG`: 음식 추천/검색/먹방 조회 결과 수, 중복 좋아요 무시, 유효하지 않은 먹방 정렬값 fallback

민감 정보는 로그에 남기지 않습니다. 특히 `Authorization` 헤더, JWT, idToken, request body 전문, SSO external ID와 성별·출생연도는 기록 대상에서 제외합니다. Google 이메일과 표시 이름은 서버로 전송하거나 저장하지 않습니다.

`local` 프로파일은 애플리케이션 DEBUG 로그와 Hibernate SQL·바인딩
파라미터 로그를 출력합니다. `prod` 프로파일은 SQL과 바인딩 파라미터
로그를 `OFF`로 설정해 운영 로그에 쿼리와 파라미터 값이 남지 않도록 합니다.

### Apple 인증 실패 추적

Apple 인증 실패는 운영 환경에서도 `WARN`으로 기록합니다. 로그 패턴의
`requestId`를 요청 완료 로그의 HTTP 상태와 연결해 확인합니다.

```text
Apple authentication failed. stage=id_token_validation, reason=audience_mismatch
Apple authentication failed. stage=code_exchange, status=400, appleError=invalid_client
```

- `id_token_validation`: `client_id_missing`, `raw_nonce_missing`, `issuer_mismatch`,
  `audience_mismatch`, `expiration_missing`, `token_expired`, `subject_missing`,
  `nonce_mismatch`, `signature_or_token_format_invalid`, `verification_key_unavailable`
- `code_exchange`: Apple HTTP 상태와 허용된 오류 코드, 또는
  `incomplete_token_response`, `connection_or_response_failure`
- `exchanged_id_token_validation`: code 교환 후 받은 토큰 검증 실패. 같은 requestId의
  `id_token_validation` 로그에서 검증 사유 확인
- `account_match`: 최초 토큰과 교환된 토큰의 계정 불일치(`subject_mismatch`)

`audience_mismatch`이면 배포 환경의 `APPLE_CLIENT_ID`와 앱 Bundle ID를 비교합니다.
`invalid_client`이면 Apple client ID, Team ID, Key ID 및 서명 키 구성을 확인하고,
`invalid_grant`이면 authorization code 만료·재사용 여부를 확인합니다.
외부 응답은 허용된 오류 코드만 남기며 알 수 없거나 해석할 수 없는 오류는 `unknown`으로
기록합니다. 토큰, authorization code, nonce, 실제 claim 값, 개인키, Apple 오류 응답 본문과
예외 전문은 진단 로그에 기록하지 않습니다. 이 로그 추가로 SQL 로그 활성화는 필요하지 않습니다.

앱은 인증 API의 실패 응답 본문을 사용자에게 표시하지 않습니다. 일반 오류 안내를 로그인
모달 위 대화상자에 표시하며, 확인 후 재시도할 수 있습니다. 서버 로그 변경은 Backend
재배포, 앱 안내 변경은 새 앱 빌드 배포 후 적용됩니다.

## 데이터베이스

MySQL을 사용합니다.

```sql
CREATE DATABASE `food-recommend-service`
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_unicode_ci;
```

`local` 프로파일은 `spring.jpa.hibernate.ddl-auto=update`로 엔티티 변경을
반영합니다. `prod` 프로파일은 `ddl-auto=validate`를 사용하고, 별도
마이그레이션으로 스키마 변경을 관리합니다.

주요 테이블:

- `foods`: 음식 기본 정보. 음식 분류는 `cuisine_type` 컬럼 사용
- `food_cuisine_type_options`: 요리 유형 옵션
- `food_category_options`: 음식 카테고리 옵션
- `food_tag_options`: 검색 태그 옵션. `group_code`로 관리용 분류를 저장하고 검색 옵션 API의 태그 `groupCode`로 제공
- `mukbang_videos`: 음식별 먹방 영상
- `member_profiles`: 회원 프로필
- `member_recommendation_cuisine_types`: 회원 추천 요리 유형 조건
- `member_recommendation_categories`: 회원 추천 카테고리 조건
- `liked_foods`: 좋아요 음식
- `food_search_sessions`: 회원이 확정한 음식 검색 조건과 결과 수

공통 음식/먹방 영상/AI 레시피 엔티티는 루트의 `common-module`에서 공유합니다.

## 정적 이미지

로컬 PNG 원본을 보존하고 표시용 WebP를 공용 S3·CloudFront에서 제공합니다.
개발·운영은 같은 origin을 사용하며 표준 상대 PNG 식별 경로는 항상
`/assets/images/foods/webp-v1/<slug>.webp`로 변환합니다. DB와 외부 절대 URL은 보존하며 PNG fallback은 없습니다.
[변환·게시·설정 절차](../docs/food-image-optimization.md)를 참고합니다.

음식 이미지 파일은 CloudFront에서 제공하며 Backend는 API 응답에 이미지 URL만 포함합니다.

설정:

```yaml
app:
  assets:
    food-images-base-url: ${FOOD_IMAGES_BASE_URL:}
```

음식 이미지 파일명은 음식 영문명 기반 URL-safe slug를 사용합니다.

`FOOD_IMAGES_BASE_URL`은 로컬 개발을 포함한 모든 환경에서 필수이며 CloudFront의 HTTPS origin을 사용합니다. 추천·검색·상세·좋아요
응답의 상대 `imageUrl`에 이 주소를 결합합니다. 예를 들어 `https://images.example.com`을
설정하면 `/assets/images/foods/kimchi-jeon.png`는
`https://images.example.com/assets/images/foods/kimchi-jeon.png`로 반환됩니다.
이미 HTTP(S) 절대 URL인 값은 보존합니다. 기본 URL 끝의 슬래시는 정규화하며,
인증정보·경로·쿼리·fragment 또는 잘못된 포트가 있는 기본 URL은 시작 시 거부합니다.

설정이 없거나 빈 값·공백이면 `FOOD_IMAGES_BASE_URL은 필수 설정입니다.` 오류로 기동에 실패합니다.
Backend의 로컬 음식 이미지 제공 경로는 제거했으며, 복구 시에도 유효한 이미지 origin을 설정해야 합니다.
Backend Docker 이미지에는 `assets`를 포함하지 않습니다. 서버 배포 워크플로가 GitHub runner에서 마지막 성공 배포 이후 변경된 PNG와 신규 음식 이미지만 WebP로 변환하여 S3·CloudFront 게시를 검증한 뒤 EC2 배포와 Flyway를 진행합니다. 최초 실행·인코더 변경·명시적인 전체 복구는 전체 이미지를 처리합니다. 설정은 [서버 배포 가이드](../docs/server-deployment-pipeline.md#9-github-environment와-변수-등록)를 따릅니다.
DB 경로와 공통 엔티티는 변경하지 않으며 Backend가 S3 조회나 이미지 프록시를 수행하지 않습니다.
실제 환경 설정과 운영 전환은 별도 배포 단계에서 수행합니다.

이미지 설정과 경로 계약은 [WebP 운영 가이드](../docs/food-image-optimization.md),
게시·복구와 배포 확인은 [승인 이미지 S3 게시](../docs/food-image-publication.md)를 참고합니다.

## 모듈

- `common`: 인증 토큰, 공통 설정, 예외 응답, 요청 추적 및 이미지 URL 변환
- `food`: 추천 음식, 검색, 상세, 먹방 영상, AI 레시피, 요리 유형/카테고리/태그 옵션
- `likes`: 좋아요 음식 조회/등록/삭제
- `member`: SSO 인증, 회원 프로필, 추천 선호도
- `searchhistory`: 회원이 확정한 음식 검색 저장, 검색 조건 정규화 및 Redis 기반 중복 방지

### 공통 모듈

`common` 모듈은 여러 기능 모듈에서 함께 사용하는 백엔드 기반 기능을 제공합니다.

- JWT 액세스 토큰 발급 및 회원 ID 추출
- 인증과 SSO 설정
- API 예외 응답과 전역 예외 처리
- Request ID 생성, 전파 및 access log 기록
- 필수 이미지 origin 검증과 API 이미지 URL 변환
- 애플리케이션에서 공통으로 사용할 시간 설정

도메인별 비즈니스 규칙은 `common`에 두지 않고 해당 기능 모듈에서 관리합니다.

### 음식 모듈

`food` 모듈은 음식 카탈로그와 검색 및 추천 조회를 담당합니다.

- 요리 유형 및 카테고리 조건을 적용한 무작위 음식 추천
- 검색어, 요리 유형, 카테고리 및 태그를 이용한 음식 검색
- 음식 상세 정보, AI 레시피 및 먹방 영상 조회
- 추천과 검색 화면에서 사용할 요리 유형, 카테고리 및 태그 옵션 제공
- 다른 모듈이 음식 정보를 조회할 수 있도록 `FoodCatalog` 공개 인터페이스 제공

음식 영문명은 DB 내부 값과 이미지 URL 생성에만 사용하며 API 응답에는 노출하지 않습니다.

### 좋아요 모듈

`likes` 모듈은 회원별 좋아요 음식 관계를 관리합니다.

- 좋아요 음식 목록을 최근 등록 순서로 조회
- 동일 음식의 중복 좋아요 등록 방지
- 음식 좋아요 추가 및 삭제
- `FoodCatalog`를 통해 좋아요에 연결된 음식 정보 조회
- `MemberDeletedEvent`를 구독하여 회원 탈퇴 트랜잭션 안에서 관련 좋아요 삭제

좋아요 데이터에는 음식 엔티티를 직접 참조하지 않고 회원 ID와 음식 ID를 저장하여 모듈 경계를 유지합니다.

### 회원 모듈

`member` 모듈은 인증 세션과 회원 정보를 관리합니다.

- Google·Apple SSO 신원 검증을 이용한 로그인 및 회원 가입
- JWT 액세스 토큰과 회전 방식의 리프레시 토큰 발급
- 리프레시 토큰 갱신, 로그아웃, 재사용 탐지 및 토큰 계보 폐기
- 회원 프로필 조회 및 수정
- 추천받을 요리 유형과 카테고리 선호 조건 관리
- 회원 탈퇴와 전체 리프레시 토큰 폐기
- Apple refresh token 암호화 저장과 탈퇴 시 철회 outbox 생성
- 다른 모듈이 탈퇴 후 데이터를 정리할 수 있도록 `MemberDeletedEvent` 발행

`MemberDeletedEvent`는 회원 모듈의 공개 이벤트이며, 다른 모듈은 회원 내부 엔티티에 직접 의존하지 않고 이 이벤트를 통해 탈퇴 후속 작업을 수행합니다.

### 검색 이력 모듈

`searchhistory` 모듈은 검색 API 호출 자체가 아니라 회원이 명시적으로 확정한 검색을 저장하기 위한 모듈입니다.

현재 구현 범위:

- 검색어의 Unicode NFKC, 공백 및 영문 대소문자 정규화
- 요리 유형, 카테고리 및 태그 코드의 중복 제거와 정렬
- 정규화된 검색 조건을 이용한 SHA-256 지문 생성
- Redis Lua script와 5분 TTL을 이용한 원자적 중복 검색 예약
- 신규 검색만 DB에 한 번 저장하고 중복 검색은 기존 세션 ID 반환
- DB 트랜잭션 커밋·롤백과 Redis 예약의 확정·해제 연동
- Redis 장애 시 DB 중복 조회 없이 신규 세션 저장
- 확정 검색 당시의 결과 개수 저장
- 원본 이벤트 저장과 동의 철회를 회원 행 잠금으로 직렬화하고 최신 DB 동의로 저장 여부 결정
- 회원·점수 정책 버전별 검색 선호도 집계 결과의 Redis cache-aside 조회
- 빈 집계 결과 캐시와 Redis 장애 시 DB 읽기 fallback
- 음식 ID·요리 유형·카테고리·태그 선호도를 설정 가중치로 결합한 후보 점수 계산
- 마지막 음식 선택 후 경과 구간에 따른 감점을 적용한 최종 후보 점수 계산
- 인증된 추천 요청의 후보군을 검색 선호도 점수순으로 재정렬하는 개인화 추천
- 개인화 기능 스위치와 점수 계산 장애 시 무작위 후보 fallback

검색·추천 결과 선택 이벤트와 추천 노출 수집은 구현되어 있으며, 상세 조회·좋아요·먹방
조회 이벤트는 후속 범위입니다. 이벤트 수집과 보존 기준은 루트의
[`docs/mvp/food-search-history/event-retention-policy.md`](../docs/mvp/food-search-history/event-retention-policy.md)를 따릅니다.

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
### 오류·진단 선택 동의 2026-11-21 버전

`V8__register_2026_11_21_crash_diagnostics_consent.sql`은 자동 전송 비활성화와
GoogleDataTransport 인계 후 취소 한계를 안내하는 새 선택 동의 문서를 등록한다.
기존 동의의 자동 승계 없이 시행일부터 새 문서에 대한 동의가 필요하며, 필수 가입 동의로
전환하지 않는다. 원문 게시 → 마이그레이션 적용 → 시행일 대표 URL 전환 순서를 따른다.
자세한 내용은 [동의 문서 마이그레이션](../docs/database/consent-document-confirmation-migration.md)과
`src/main/resources/db/migration/README.md` 참고. API 형식과 이력 활용 동의 정책 버전은 변경하지 않는다.

V9는 결정 이력이 없는 11월 예정 문서 3건의 등록 데이터를 2026-10-27 시행으로 보정한다.
영구 스키마·Java 변경 없이 ID를 유지하며, 선행 조건이 다르면 UPDATE 전에 중단한다.
10월 문서 URL을 먼저 배포·검증하고 migration 적용 후 동의 API와 대표 URL을 확인한다.
