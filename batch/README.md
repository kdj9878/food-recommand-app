# Recommend Food Batch

YouTube 먹방 영상 수집과 DB upsert를 API 서버와 분리한 Spring Batch 애플리케이션입니다.

## 역할

- `food-catalog-seed.json`에서 수집 대상 음식 선택
- 카테고리별 cursor 기반 순환 수집
- YouTube `search.list`로 새 검색 결과 수집
- 기존 검색 이력과 새 video ID 병합
- YouTube `videos.list`를 50개씩 batch 조회
- `foods`, `mukbang_videos`, 검색 이력, cursor 테이블 upsert
- 실행 1회당 quota를 `4000 units` 이하로 제한

## 설정

`batch/.env` 또는 환경변수로 설정합니다. `application.yml`의 `spring.config.import`가 루트 실행 시 `batch/.env`, `batch` 디렉터리 실행 시 `.env`를 읽습니다. 같은 이름의 실제 환경변수가 있으면 환경변수가 우선합니다.

```properties
DB_URL=jdbc:mysql://localhost:3306/recommend_food
DB_USERNAME=...
DB_PASSWORD=...
YOUTUBE_API_KEY=...
MUKBANG_COLLECTION_ENABLED=true
```

`.env`나 환경변수에 DB 접속 정보가 없으면 애플리케이션은 시작하지 않습니다.

IDE에서 직접 실행할 때는 `src/main/resources/application.yml`이 실행 클래스패스에 복사되어 있어야 합니다. Gradle `bootRun`은 이 과정을 자동으로 수행합니다.

기본 스케줄은 하루 2회입니다.

```yaml
mukbang.collection.cron: "0 0 3,15 * * *"
```

## 실행

```bash
cd batch
./gradlew bootRun
```

기본값은 스케줄만 등록하고, `mukbang.collection.enabled=false`이면 Job을 실행하지 않습니다.

## 테스트

```bash
cd batch
./gradlew test
```
