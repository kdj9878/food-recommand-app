# Recommend Food Batch

YouTube 먹방 영상 수집과 검색 결과 정리를 API 서버와 분리한 Spring Batch 애플리케이션입니다.

## 기술 스택

- Java 21
- Spring Boot 3.4.5
- Spring Batch
- Spring Data JPA
- Spring Data Redis
- MySQL 8.x
- YouTube Data API
- AWS SDK for Java 2.x (S3)

## 역할

- `seed/cuisines/*.json`에서 요리 유형별 수집 대상 음식과 AI 레시피 선택
- 요리 유형별 cursor 기반 순환 수집
- YouTube `search.list`로 새 검색 결과 수집
- 기존 검색 이력과 새 video ID 병합
- YouTube `videos.list`를 50개씩 batch 조회
- `foods`, `food_ai_recipes`, `mukbang_videos`, 검색 이력, cursor 테이블 upsert
- `mukbang_search_results` 검색 이력 retention 정리
- 회원별 음식 검색 이력 최근성 점수 집계
- 보존 기간이 지난 개인화 추천 품질 집계 정리
- 탈퇴 후 90일이 지난 회원 tombstone과 폐기 Refresh Token 물리 삭제
- 사용할 수 없게 된 뒤 90일이 지난 Refresh Token 감사 레코드 물리 삭제
- 탈퇴한 Apple 회원의 refresh token 철회와 실패 재시도
- 기존 Apple credential의 활성 키 재암호화
- 실행 1회당 YouTube quota를 설정값 이하로 제한

## 설정

`batch/.env` 또는 환경변수로 설정합니다. `application.yml`의 `spring.config.import`가 루트 실행 시 `batch/.env`, `batch` 디렉터리 실행 시 `.env`를 읽습니다. 같은 이름의 실제 환경변수가 있으면 환경변수가 우선합니다.

```properties
DB_URL=jdbc:mysql://localhost:3306/food-recommend-service?serverTimezone=Asia/Seoul&characterEncoding=UTF-8
DB_USERNAME=root
DB_PASSWORD=
REDIS_HOST=localhost
REDIS_PORT=6379
REDIS_PASSWORD=
REDIS_CONNECT_TIMEOUT=1s
REDIS_TIMEOUT=1s
YOUTUBE_API_KEY=...
MUKBANG_COLLECTION_ENABLED=true
MUKBANG_SEARCH_RESULT_RETENTION_ENABLED=true
FOOD_IMAGE_STORAGE_TYPE=local
FOOD_IMAGES_S3_BUCKET=
AWS_REGION=
MEMBER_TOMBSTONE_RETENTION_ENABLED=true
MEMBER_TOMBSTONE_RETENTION_CRON=0 0 7 * * *
MEMBER_TOMBSTONE_RETENTION_PERIOD=90d
MEMBER_TOMBSTONE_RETENTION_DELETE_CHUNK_SIZE=100
MEMBER_REFRESH_TOKEN_RETENTION_ENABLED=true
MEMBER_REFRESH_TOKEN_RETENTION_CRON=0 30 7 * * *
MEMBER_REFRESH_TOKEN_RETENTION_PERIOD=90d
MEMBER_REFRESH_TOKEN_RETENTION_DELETE_CHUNK_SIZE=1000
APPLE_TOKEN_REVOCATION_ENABLED=true
APPLE_TOKEN_REVOCATION_CRON=0 * * * * *
APPLE_TOKEN_REVOCATION_BATCH_SIZE=20
APPLE_TOKEN_REVOCATION_MAX_ATTEMPTS=10
APPLE_TOKEN_REVOCATION_INITIAL_BACKOFF=1m
APPLE_TOKEN_REVOCATION_MAX_BACKOFF=6h
APPLE_CLIENT_ID=<IOS_BUNDLE_ID>
APPLE_TEAM_ID=<APPLE_DEVELOPER_TEAM_ID>
APPLE_KEY_ID=<APPLE_SIGN_IN_KEY_ID>
APPLE_PRIVATE_KEY=<APPLE_SIGN_IN_PRIVATE_KEY_PEM>
APPLE_CREDENTIAL_ENCRYPTION_ACTIVE_KEY_VERSION=v1
APPLE_CREDENTIAL_ENCRYPTION_KEYS=v1=<BASE64_ENCODED_32_BYTE_KEY>
APPLE_CREDENTIAL_REENCRYPTION_ENABLED=false
APPLE_CREDENTIAL_REENCRYPTION_CRON=0 */5 * * * *
APPLE_CREDENTIAL_REENCRYPTION_BATCH_SIZE=100
FOOD_SEARCH_HISTORY_RETENTION_ENABLED=true
FOOD_SEARCH_HISTORY_RETENTION_CRON=0 0 6 * * *
FOOD_SEARCH_HISTORY_RETENTION_PERIOD=90d
FOOD_SEARCH_HISTORY_RETENTION_DELETE_CHUNK_SIZE=1000
FOOD_SEARCH_PREFERENCE_AGGREGATION_ENABLED=true
FOOD_RECOMMENDATION_QUALITY_AGGREGATION_ENABLED=true
FOOD_RECOMMENDATION_QUALITY_AGGREGATION_CRON=0 30 5 * * *
FOOD_RECOMMENDATION_QUALITY_RETENTION_ENABLED=true
FOOD_RECOMMENDATION_QUALITY_RETENTION_CRON=0 30 6 * * *
FOOD_RECOMMENDATION_QUALITY_RETENTION_PERIOD=P24M
FOOD_RECOMMENDATION_QUALITY_RETENTION_DELETE_CHUNK_SIZE=1000
FOOD_RECOMMENDATION_QUALITY_PROTECTED_POLICY_VERSIONS=
FOOD_SEARCH_FOOD_BASE_SCORE=4.0
FOOD_SEARCH_CUISINE_TYPE_BASE_SCORE=3.0
FOOD_SEARCH_CATEGORY_BASE_SCORE=2.0
FOOD_SEARCH_TAG_BASE_SCORE=1.0
FOOD_SEARCH_SCORE_HALF_LIFE=30d
FOOD_SEARCH_SCORE_LOOKBACK_PERIOD=90d
FOOD_SEARCH_SCORE_POLICY_VERSION=v1
FOOD_SEARCH_REPEAT_DECAY_WINDOW=1d
FOOD_SEARCH_REPEAT_DECAY_RATE=0.5
FOOD_SEARCH_SELECTION_BEHAVIOR_WEIGHT=6.0
FOOD_RECOMMENDATION_SELECTION_BEHAVIOR_WEIGHT=8.0
FOOD_SEARCH_AGGREGATION_QUALITY_ENABLED=true
FOOD_SEARCH_AGGREGATION_MINIMUM_MEMBER_COVERAGE=0.9
FOOD_SEARCH_AGGREGATION_FAIL_ON_QUALITY_VIOLATION=false
HISTORY_USAGE_CONSENT_POLICY_VERSION=2026-09-01
SPRING_PROFILES_ACTIVE=local
```

위 블록은 로컬 설정 템플릿입니다. 실제 비밀번호, API key, Apple private key와 암호화
키는 저장소에 커밋하지 않습니다. `APPLE_PRIVATE_KEY`는 `.p8` 전체 내용을 설정하며,
환경변수에서는 실제 줄바꿈 또는 `\n`으로 이스케이프한 줄바꿈을 사용할 수 있습니다.
properties 형식의 `.env`에는 줄바꿈을 `\n`으로 기록합니다.

각 Job은 대응하는 `*_ENABLED` 값으로 애플리케이션은 유지한 채 cron 실행 여부를 제어합니다.
일반 Job은 기존 동작을 유지하도록 기본적으로 활성화되지만, 운영 키 교체 때만 사용하는
Apple credential 재암호화 Job은 기본값이 `false`입니다.

Backend와 Batch에는 같은 `APPLE_CREDENTIAL_ENCRYPTION_KEYS` 키 링을 배포해야 합니다.
Backend가 활성 키로 저장한 credential을 Batch가 복호화할 수 있도록 기존 키 버전도 철회 outbox가
모두 처리될 때까지 유지합니다. 철회 Job은 outbox 행의 `key_version`으로 복호화 키를 선택합니다.
`APPLE_CREDENTIAL_ENCRYPTION_ACTIVE_KEY_VERSION`은 재암호화 Job을 활성화할 때만 Batch에서
필요합니다.

Apple credential 스키마와 키 교체 절차는
[Apple credential 마이그레이션 가이드](../docs/database/apple-credential-migration.md)를 따릅니다.

Apple 철회와 credential 재암호화 Scheduler는 UTC를 명시합니다. 별도로 UTC가 명시되지 않은
Scheduler의 cron은 JVM 기본 시간대를 따르므로 배포 환경의 시간대 설정과 함께 확인합니다.

공통 설정은 `application.yml`, 로컬 개발 설정은 `application-local.yml`,
운영 설정은 `application-prod.yml`에 분리되어 있습니다. 환경별 설정이
누락되지 않도록 실행 시 `SPRING_PROFILES_ACTIVE`를 반드시 지정합니다.

운영 환경에서는 `SPRING_PROFILES_ACTIVE=prod`를 지정합니다. `prod` 프로파일은
`application-prod.yml`을 추가로 로드하고 다음 정책을 적용합니다.

- Hibernate는 `ddl-auto=validate`로 DB 스키마를 검증하며 자동 변경하지 않음
- Spring Batch 메타데이터 테이블은 `initialize-schema=never`로 자동 생성하지 않음
- Hibernate SQL과 바인딩 파라미터 로그를 비활성화함

따라서 운영 배포 전에 엔티티용 스키마와 Spring Batch 메타데이터 테이블을 별도
마이그레이션으로 준비해야 합니다. 로컬 개발은
`SPRING_PROFILES_ACTIVE=local`로 실행하며, Hibernate 스키마 업데이트와
Spring Batch 메타데이터 테이블 초기화를 활성화합니다. 기본 애플리케이션 로그는 `INFO`,
Hibernate SQL과 바인딩 로그는 `OFF`입니다. SQL 진단이 필요할 때만 `sql-debug` 프로필을
추가합니다.
검색 이력 스키마와 배치 활성화 순서는
[`docs/database/search-history-migration-deployment.md`](../docs/database/search-history-migration-deployment.md)를 따릅니다.

`.env`나 환경변수에 DB 접속 정보가 없으면 애플리케이션은 시작하지 않습니다.

`/actuator/prometheus`는 Prometheus가 수집할 원본 지표만 제공하며 UI를 제공하지
않습니다. 지표 검색과 그래프를 사용하려면 애플리케이션과 별도로 Prometheus 서버를
설치·실행한 뒤 기본 주소인 `http://localhost:9090`에 접속해야 합니다. Grafana
대시보드는 Prometheus 서버를 datasource로 연결해 사용합니다.

Prometheus 서버 기동, target 등록과 Grafana 대시보드 연결 방법은
[Prometheus·Grafana 운영 접속 가이드](../docs/mvp/food-search-history/monitoring-access-guide.md)를
참고합니다.

IDE에서 직접 실행할 때는 `src/main/resources/application.yml`이 실행 클래스패스에 복사되어 있어야 합니다. Gradle `bootRun`은 이 과정을 자동으로 수행합니다.

## 수집 배치

기본 스케줄은 매일 새벽 3시입니다.

`seed/cuisines/{cuisineType}.json`에 음식을 추가하거나 수정한 뒤 선택, YouTube 수집과
DB 반영까지 이어지는 상세 흐름은
[음식 카테고리 시드 추가 및 반영 흐름](../docs/food-category-seed-processing-flow.md)을 참고합니다.

```yaml
mukbang:
  collection:
    enabled: true
    run-on-startup: false
    cron: "0 0 3 * * *"
    seed-directory: ../seed/cuisines
    food-image-directory: ../assets/images/foods
    query-template: "{food} 먹방"
    videos-per-food: 50
    food-limit-per-category: 5
    quota-limit-units: 4000
```

DB에 아직 없는 신규 음식은 설정된 저장소에 `englishName` 기반 PNG 이미지가 있을 때만
YouTube 검색과 음식·AI 레시피·검색 결과·영상 데이터 반영을 수행합니다.
기존 음식은 이미지 저장소를 조회하지 않고 기존 수집 흐름을 유지합니다.
이미지가 없으면 해당 실행에서는 건너뛰며, 커서가 다시 순환해 왔을 때 재확인합니다.

### 이미지 저장소

| 설정 | 기본값·조건 |
| --- | --- |
| `FOOD_IMAGE_STORAGE_TYPE` | `local` 기본, AWS 배포에서는 `s3` |
| `FOOD_IMAGES_S3_BUCKET` | `s3` 모드 필수, 이미지 전용 버킷 |
| `AWS_REGION` | `s3` 모드 필수, 현재 인프라는 `ap-northeast-2` |
| `mukbang.collection.food-image-directory` | `local` 모드의 PNG 디렉터리 |

`local`은 기존 `food-image-directory` 아래의 일반 파일을 확인하며 AWS 설정이나 인증이 필요하지 않습니다.
`s3`는 `assets/images/foods/{slug}.png` 키를 `HeadObject`로 확인합니다.
DB에는 기존 `/assets/images/foods/{slug}.png` 상대 경로를 유지하며 이미지 본문 다운로드나 업로드는 수행하지 않습니다.
지원하지 않는 모드, S3 버킷·리전 누락 또는 빈 값은 시작 시 실패합니다. S3 모드에서 로컬 디렉터리는 필요하지 않습니다.

S3의 `404`만 이미지 누락으로 처리합니다. `403` 등 권한 오류와 인증·통신 오류는 Job을 실패시키고
해당 실행의 DB 변경과 커서 이동을 롤백합니다. SDK 표준 재시도는 일시 오류에 대해 최초 요청 포함 최대 3회이며,
연결 제한 2초, 시도당 제한 5초, 전체 API 호출 제한 20초를 적용합니다.
정책은 [AWS SDK 재시도](https://docs.aws.amazon.com/sdk-for-java/latest/developer-guide/retry-strategy.html)를 따릅니다.

인증은 SDK 기본 자격 증명 체인을 사용하고 운영에서는 EC2 역할의 임시 자격 증명을 사용합니다.
이미지 접두사의 `s3:GetObject`와 이미지 전용 버킷의 `s3:ListBucket`이 필요합니다.
후자는 없는 이미지의 `404`와 권한 부족 `403`을 구분하기 위한 권한이며 쓰기 권한은 필요하지 않습니다.
관리 정책과 연결 대상은 [AWS IAM 정책 목록](../docs/aws-iam-policies.md),
리소스·실행 역할 확인 기준은 [이미지 배포·교체 확인](../docs/food-image-publication.md#배포교체-확인)을 참고합니다.
회귀 테스트는 로컬 HTTP 대역과 테스트용 자격 증명을 사용합니다.

#### 로컬 개발 버킷의 실제 HEAD 검증

`FoodImageS3LiveTest`는 애플리케이션을 기동하지 않고 실제 저장소 설정과
`S3FoodImageAvailability`만 사용합니다. DB·Redis·수집 Job에 접근하지 않고 S3 HEAD 요청만 실행합니다.
일반 테스트에서는 건너뛰며 다음 변수를 명시한 경우에만 AWS에 요청합니다.

```bash
AWS_PROFILE='<개발_이미지_읽기_전용_프로필>' \
AWS_REGION=ap-northeast-2 \
FOOD_IMAGES_S3_BUCKET='<개발_음식_이미지_버킷>' \
FOOD_IMAGE_S3_LIVE_CHECK=true \
./gradlew test --tests 'com.recommendfood.batch.config.FoodImageS3LiveTest' --rerun-tasks
```

개발 전용 읽기 역할의 임시 자격 증명을 준비하고 먼저 같은 프로필의 STS 호출 주체를 확인합니다.
운영 DB 터널용 프로필이나 업로드 사용자의 자격 증명을 대신 사용하지 않습니다.
버킷은 `recommend-food-food-images-dev-<suffix>-<account>` 형식, 리전은 서울만 허용합니다.
기존 김치전 이미지는 존재하고 `food-image-live-check-missing.png`는 없는 상태가 전제입니다.
테스트는 기존 이미지의 `true`, 없는 이미지의 `false`를 검증하며 `403`·인증 오류 등은 실패합니다.
이 검사는 쓰기 거부나 컨테이너의 인증까지 검증하지 않습니다.
SSO 로그인과 STS 확인에는 같은 읽기 전용 프로필을 사용합니다.
기존 DB 터널용 SSO 세션·credentials 파일은 유지하며 Java SDK의 SSO 인증에는 `sso`·`ssooidc` 모듈이 필요합니다.
쓰기·삭제 거부는 정책 시뮬레이션 등 객체를 변경하지 않는 방식으로 별도 확인합니다.
과거 구성·실행 결과는 [Notion S3 이전 기록](https://app.notion.com/p/6cc02e5184fb83db87e8015b1f88edf8)에서 관리합니다.

수집 Job:

- Job: `mukbangVideoCollectionJob`
- Step: `mukbangVideoCollectionStep`
- Launcher: `MukbangVideoCollectionJobLauncher`
- Scheduler: `MukbangVideoCollectionScheduler`

기동 직후 1회 실행이 필요한 경우에만 실행 시점에 덮어씁니다.

```bash
cd batch
SPRING_PROFILES_ACTIVE=local ./gradlew bootRun --args='--mukbang.collection.run-on-startup=true'
```

### 수집 로그와 운영 지표

기본 로그는 Job 실행 시작과 완료 요약, 할당량 부족 중단 및 실패만 기록합니다. 음식별
수집 진행과 현재 할당량은 `DEBUG` 로그이므로 운영 및 일반 로컬 실행에서는 출력하지
않습니다. 완료 요약에는 처리 음식 수, 저장 영상 수, 예상 YouTube 할당량과 처리 시간이
포함됩니다.

로그 파일은 파일당 10MB, 최대 14일, 전체 300MB까지 보존합니다.

Prometheus의 `/actuator/prometheus`에서 다음 지표를 확인할 수 있습니다. 음식명과 회원 ID는
metric tag에 포함하지 않습니다.

- `mukbang_collection_executions_total{result="success|failure"}`: 실행 결과별 횟수
- `mukbang_collection_foods_total`: 처리 음식 누적 수
- `mukbang_collection_videos_total`: 저장·갱신 영상 누적 수
- `mukbang_collection_youtube_quota_units_total`: 예상 YouTube 할당량 누적 사용량
- `mukbang_collection_duration_seconds{result="success|failure"}`: 실행 결과별 처리 시간

일반 로컬 실행에서는 Hibernate SQL과 바인딩 값을 출력하지 않습니다. SQL 분석이 필요한
경우에만 `sql-debug` 프로필을 추가합니다.

```bash
cd batch
SPRING_PROFILES_ACTIVE=local,sql-debug ./gradlew bootRun
```

`sql-debug`는 SQL을 `DEBUG`, 바인딩 값을 `TRACE`로 출력하므로 진단 완료 후 일반
`local` 프로필로 복귀합니다.

## 검색 결과 정리 배치

`mukbang_search_results`는 검색 결과 병합과 재사용을 위한 캐시성 테이블입니다. 레코드가 계속 누적되지 않도록 정리 배치를 별도로 실행합니다.

기본 스케줄은 매일 새벽 4시입니다.

```yaml
mukbang:
  search-result-retention:
    enabled: true
    cron: "0 0 4 * * *"
    max-results-per-query: 300
    delete-batch-size: 1000
```

정리 기준:

- `(cuisine_type, food_name, query)` 조합별로 `result_order asc, id asc` 기준 상위 `max-results-per-query`개 보존
- 초과분은 `delete-batch-size` 단위로 반복 삭제
- 삭제 chunk마다 `REQUIRES_NEW` 트랜잭션으로 커밋

관련 구성:

- Job: `mukbangSearchResultRetentionJob`
- Step: `mukbangSearchResultRetentionStep`
- Launcher: `MukbangSearchResultRetentionJobLauncher`
- Scheduler: `MukbangSearchResultRetentionScheduler`
- Chunk service: `MukbangSearchResultRetentionChunkService`

성능을 위해 다음 인덱스를 사용합니다.

```sql
CREATE INDEX idx_mukbang_search_result_retention
ON mukbang_search_results (cuisine_type, food_name, query, result_order, id);
```

개발 DB에 직접 반영할 때는 위 `CREATE INDEX` 구문을 실행합니다.

## 탈퇴 회원 tombstone 정리 배치

회원 탈퇴 시 식별정보를 제거한 `member_profiles` tombstone은 90일 동안 보관한 뒤
`memberTombstoneRetentionJob`에서 물리 삭제합니다.

```yaml
member:
  tombstone-retention:
    enabled: true
    cron: "0 0 7 * * *"
    retention-period: 90d
    delete-chunk-size: 100
```

처리 방식:

- Job: `memberTombstoneRetentionJob`
- Step: `memberTombstoneRetentionStep`
- 기준: `withdrawn_at < requestedAt - retentionPeriod`
- 정확히 90일이 된 tombstone은 보존하고 90일을 초과한 다음 실행부터 삭제
- chunk마다 `REQUIRES_NEW` 트랜잭션으로 독립 커밋
- 회원 FK를 참조하는 폐기 Refresh Token을 먼저 삭제한 뒤 tombstone 삭제
- 활성 회원과 `withdrawn_at`이 없는 행은 삭제 대상에서 제외

대상 조회에는 다음 인덱스가 필요합니다.

```sql
CREATE INDEX idx_member_profile_tombstone_retention
ON member_profiles (status, withdrawn_at, id);
```

## Refresh Token 감사 레코드 정리 배치

만료 또는 폐기된 Refresh Token의 SHA-256 해시와 감사 레코드는 토큰을 사용할 수 없게 된
시점부터 90일간 보관한 뒤 `memberRefreshTokenRetentionJob`에서 물리 삭제합니다.

```yaml
member:
  refresh-token-retention:
    enabled: true
    cron: "0 30 7 * * *"
    retention-period: 90d
    delete-chunk-size: 1000
```

처리 방식:

- Job: `memberRefreshTokenRetentionJob`
- Step: `memberRefreshTokenRetentionStep`
- 기준: token family의 모든 `expires_at`, `revoked_at`이 `requestedAt - retentionPeriod` 미만
- 정확히 경계 시각인 토큰과 경계 이후 토큰이 하나라도 있는 family는 전체 보존
- `ACCOUNT_DELETED` 토큰이 있는 family는 회원 tombstone 정리 배치에 위임
- token ID chunk마다 `REQUIRES_NEW` 트랜잭션으로 독립 커밋

대상 조회에는 다음 인덱스를 사용합니다.

```sql
CREATE INDEX idx_member_refresh_token_retention
ON member_refresh_tokens (expires_at, revoked_at, id);
```

## 검색 선호도 집계 배치

최근 검색 이력이 있는 회원을 chunk 단위로 읽어 음식, 요리 유형, 카테고리 및 태그별
최근성 점수를 `food_search_preference_aggregates`에 저장합니다.

기본 스케줄은 매일 새벽 5시입니다.

```yaml
food-search:
  preference-aggregation:
    enabled: true
    cron: "0 0 5 * * *"
    member-chunk-size: 100
    food-base-score: 4.0
    cuisine-type-base-score: 3.0
    category-base-score: 2.0
    tag-base-score: 1.0
    half-life: 30d
    lookback-period: 90d
    policy-version: v1
    repeat-decay:
      window: 1d
      rate: 0.5
    behavior-weight:
      search-selection-weight: 6.0
      recommendation-selection-weight: 8.0
    quality:
      enabled: true
      minimum-member-coverage: 0.9
      fail-on-violation: false
```

처리 방식:

- Job: `foodSearchPreferenceAggregationJob`
- Step: `foodSearchPreferenceAggregationStep`
- 조회 기간 내 검색 이력이 있는 고유 회원 ID를 JPA paging reader로 조회
- 한 chunk에서 기본 100명의 회원을 처리
- 모든 회원은 Job 시작 시 생성한 동일한 `calculatedAt`을 사용
- 회원별 집계는 `REQUIRES_NEW` 트랜잭션으로 격리
- 동일 회원과 정책 버전의 기존 결과를 삭제한 뒤 새 결과 저장
- 회원별 DB 집계 커밋 후 동일 회원·정책 버전의 Redis 선호도 캐시 삭제
- Redis 무효화 실패 시 DB 집계는 유지하고 캐시 TTL 만료 또는 다음 배치에서 복구
- 정규화 검색어가 실제 음식명과 정확히 일치할 때만 음식 점수 반영
- 실패 후 Job을 재실행해도 집계 행이 중복되지 않음
- 동일 조건 반복 검색은 설정된 시간 창과 감쇠율로 기여도를 축소
- 검색 결과 선택과 추천 결과 선택은 별도 행동 가중치로 음식 점수에 합산
- 현재 이력 활용 정책에 동의한 회원만 집계 대상으로 조회
- 집계 시작과 저장 직전에 동의를 확인하고 철회 회원의 기존 정책별 집계를 모두 삭제
- Job 완료 후 집계 대상 대비 결과 보유 회원 비율과 0 이하 점수를 검증
- Job 종료 상태는 정책 버전과 `calculatedAt` 조합을 멱등 키로 한 행에 저장
- 동일 상태의 종료 통지는 최초 완료 시각을 보존하고 추가 저장하지 않음
- 실패·중단 Job의 성공 재실행은 기존 상태를 `COMPLETED`로 갱신
- `COMPLETED` 상태는 뒤늦게 도착한 실패·중단 통지로 강등하지 않음
- 동시 최초 저장은 DB 유니크 제약 충돌 후 기존 실행 상태를 재조회해 복구

## 개인화 추천 품질 집계 배치

`foodRecommendationQualityAggregationJob`은 매일 UTC 기준 전날의 추천 노출·선택을
`food_recommendation_quality_aggregates`에 다시 계산해 저장합니다.

- 추천 음식 단위 노출 수와 선택률
- 선택된 음식의 평균 노출 위치
- 고유 음식 비율인 추천 다양성
- `1 - 다양성`으로 계산한 반복 노출 비율
- 공통 추천과 개인화 추천을 별도 결과 행으로 저장
- 기본 스케줄: 매일 05:30

## 개인화 추천 품질 보존 배치

`foodRecommendationQualityRetentionJob`은 보존 기간이 지난
`food_recommendation_quality_aggregates`를 chunk 단위로 삭제합니다.

- Job: `foodRecommendationQualityRetentionJob`
- Step: `foodRecommendationQualityRetentionStep`
- Launcher: `FoodRecommendationQualityRetentionJobLauncher`
- Scheduler: `FoodRecommendationQualityRetentionScheduler`
- 기본 cron: 매일 06:30
- 기준 일자: Job 실행 시점의 UTC 날짜
- 기본 보존 기간: 24개월(`P24M`)
- 기본 삭제 chunk: 1,000건
- 기준 일자에서 보존 기간을 뺀 날짜와 같은 집계는 보존하고 그보다 오래된 집계만 삭제
- 현재 `FOOD_SEARCH_SCORE_POLICY_VERSION`과
  `FOOD_RECOMMENDATION_QUALITY_PROTECTED_POLICY_VERSIONS`에 지정한 롤백 정책은 기간과 관계없이 보존
- 각 삭제 chunk는 `REQUIRES_NEW` 트랜잭션으로 독립 커밋

대상 조회에는 다음 인덱스를 사용합니다.

```sql
CREATE INDEX idx_food_recommendation_quality_retention
ON food_recommendation_quality_aggregates (aggregation_date, policy_version, id);
```

삭제 수, 실패, 처리 시간, 마지막 성공 시각, 연속 실패와 backlog는
`recommend_food_data_lifecycle_*` Prometheus 지표에서
`operation="recommendation_quality_retention"` 또는
`data_type="recommendation_quality_aggregate"` 태그로 확인합니다.

## Apple token 철회 배치

`appleTokenRevocationJob`은 Backend가 회원 탈퇴 트랜잭션에서 생성한
`apple_token_revocation_jobs` outbox를 처리합니다.

- Job: `appleTokenRevocationJob`
- Step: `appleTokenRevocationStep`
- Launcher: `AppleTokenRevocationJobLauncher`
- Scheduler: `AppleTokenRevocationScheduler`
- 기본 실행: UTC 기준 매분
- 처리 단위: 작업별 `REQUIRES_NEW` 트랜잭션과 행 잠금
- 성공: outbox 암호문 즉시 삭제
- 실패: 1분부터 최대 6시간까지 지수 backoff, 기본 10회 시도
- 소진: `EXHAUSTED` 상태로 보존하고 운영 조치 대기

`APPLE_CLIENT_ID`는 해당 refresh token을 발급할 때 사용한 iOS Bundle ID와 일치해야 합니다.
Apple API 호출마다 5분 동안 유효한 client secret을 생성하므로 `APPLE_TEAM_ID`,
`APPLE_KEY_ID`, `APPLE_PRIVATE_KEY`도 함께 필요합니다. private key 오류, credential 복호화 실패와
Apple API 오류는 작업 실패로 기록되어 같은 재시도 정책을 따릅니다.

철회 기능이 활성화되어 있으면 기동 시 `APPLE_CLIENT_ID`, `APPLE_TEAM_ID`, `APPLE_KEY_ID`,
`APPLE_PRIVATE_KEY`, `APPLE_CREDENTIAL_ENCRYPTION_KEYS`의 누락 여부를 검증합니다. 필수 설정이
비어 있으면 처리 시점까지 미루지 않고 Batch 기동을 실패시킵니다. 재시도와 소진 로그의
`failureType`은 다음 값으로 원인을 구분하며 refresh token, private key와 암호문은 기록하지
않습니다.

| `failureType` | 의미 |
| --- | --- |
| `credential_decryption` | credential 키 누락·불일치 또는 암호문 검증 실패 |
| `client_secret_generation` | Team ID, Key ID 또는 private key로 client secret 생성 실패 |
| `apple_api_connection` | Apple 철회 API 연결 또는 제한 시간 실패 |
| `apple_api_response` | Apple 철회 API가 오류 상태로 응답 |

`APPLE_TOKEN_REVOCATION_ENABLED=false`는 cron 실행만 중지하며 기존 outbox를 삭제하거나
상태를 변경하지 않습니다. Scheduler는 `PENDING` 작업만 자동 처리하므로 `EXHAUSTED` 작업은
자동 재시도되지 않습니다. 원인을 해결한 뒤 별도로 검토된 운영 절차로 작업을 다시
`PENDING` 상태로 전환해야 하며, 암호문을 임의로 삭제하지 않습니다.

Prometheus의 `recommend_food_apple_token_revocation_total`에서 `success`, `retry`,
`exhausted`, `execution_failure` 결과를 확인합니다. `exhausted` 증가에는 운영 경보를 설정합니다.

## Apple credential 재암호화 배치

`appleCredentialReencryptionJob`은 활성 키 버전과 다른 `member_apple_credentials` 행을
실행당 최대 설정 개수만큼 다시 암호화합니다.

- Job: `appleCredentialReencryptionJob`
- Step: `appleCredentialReencryptionStep`
- Launcher: `AppleCredentialReencryptionJobLauncher`
- Scheduler: `AppleCredentialReencryptionScheduler`
- 기본 실행: 비활성화, 활성화 시 UTC 기준 5분마다
- 처리 단위: credential별 `REQUIRES_NEW` 트랜잭션과 행 잠금
- 동시 로그인·탈퇴: 잠금 이후 행이 없거나 이미 활성 키이면 건너뜀
- 실패: 같은 실행의 나머지 행을 처리한 뒤 Job을 실패로 기록

키 교체 기간에만 두 키를 모두 포함한 키 링과 새 활성 버전을 설정하고 Batch를 재기동합니다.

```properties
APPLE_CREDENTIAL_ENCRYPTION_ACTIVE_KEY_VERSION=v2
APPLE_CREDENTIAL_ENCRYPTION_KEYS=v1=<OLD_BASE64_KEY>,v2=<NEW_BASE64_KEY>
APPLE_CREDENTIAL_REENCRYPTION_ENABLED=true
```

이전 버전의 credential 수가 0이 될 때까지 완료 로그의 `candidateCount`와 `updatedCount`,
키 버전별 DB 집계를 확인합니다. 완료 후 `APPLE_CREDENTIAL_REENCRYPTION_ENABLED=false`로
되돌리고 Batch를 재기동합니다. 철회 outbox에 이전 키 행이 남아 있으면 이전 키는 제거하지
않습니다.

## 실행

개발 중에는 Gradle `bootRun`으로 실행합니다.

```bash
cd batch
SPRING_PROFILES_ACTIVE=local ./gradlew bootRun
```

기본값은 애플리케이션 기동 직후 수집 Job을 실행하지 않고, 각 cron 스케줄에 따라 실행합니다.

## JAR 백그라운드 실행

JAR를 빌드합니다.

```bash
cd batch
./gradlew bootJar
```

빌드 결과 JAR를 백그라운드에서 실행합니다. 작업 디렉터리를 `batch`로 두어야 `../seed/...`와 `../logs/...` 경로가 정상 해석됩니다.

```bash
cd batch
mkdir -p ../logs/batch
SPRING_PROFILES_ACTIVE=local nohup java -jar build/libs/recommend-food-batch-0.0.1-SNAPSHOT.jar > /dev/null 2>&1 &
```

운영 프로파일로 실행할 때는 환경변수를 지정합니다.

```bash
SPRING_PROFILES_ACTIVE=prod nohup java -jar build/libs/recommend-food-batch-0.0.1-SNAPSHOT.jar > /dev/null 2>&1 &
```

로그 확인:

```bash
tail -f ../logs/batch/recommend-food-batch.log
```

프로세스 확인:

```bash
pgrep -fl 'recommend-food-batch-0.0.1-SNAPSHOT.jar'
```

종료:

```bash
kill <PID>
```

일반 종료로 멈추지 않을 때만 강제 종료합니다.

```bash
kill -9 <PID>
```

현재 설정은 `spring.batch.job.enabled=false`입니다. Spring Boot 기본 Job runner는 빈 JobParameters로 실행되어 이미 완료된 JobInstance를 다시 실행하지 않을 수 있으므로 사용하지 않습니다.

## 테스트

```bash
cd batch
./gradlew test
```

JaCoCo 커버리지 리포트:

```bash
cd batch
./gradlew test jacocoTestReport
```

HTML 리포트는 `batch/build/reports/jacoco/test/html/index.html`에서 확인합니다. `test` task 이후 `jacocoTestReport`가 자동 실행되도록 설정되어 있어 일반 테스트 실행만으로도 리포트가 갱신됩니다.

커버리지 산정에서는 애플리케이션 시작 클래스, 설정/프로퍼티, DTO/record/request/response, JPA entity/domain/repository, scheduler/launcher/runner, YouTube client adapter, QueryDSL 생성 클래스 등을 제외하고 서비스 로직 중심으로 측정합니다.

## 개발 메모

- 음식 분류는 `country`가 아니라 `cuisineType`/`cuisine_type` 명칭을 사용합니다.
- `food-limit-per-category` 설정명은 기존 호환성을 위해 유지하지만, seed 최상위 그룹은 요리 유형입니다.
- YouTube API quota 사용량은 수집 로그에 남습니다.
