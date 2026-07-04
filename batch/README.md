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

기본 스케줄은 하루 1회입니다.

```yaml
mukbang.collection.run-on-startup: false
mukbang.collection.cron: "0 0 3 * * *"
```

## 실행

개발 중에는 Gradle `bootRun`으로 실행합니다.

```bash
cd batch
./gradlew bootRun
```

기본값은 애플리케이션 기동 직후 Job을 실행하지 않고, `mukbang.collection.cron` 스케줄에 따라 실행합니다. `mukbang.collection.enabled=false`이면 Job을 실행하지 않습니다.

당장 1회 실행하고 싶을 때만 `run-on-startup`을 실행 시점에 덮어씁니다.

```bash
cd batch
./gradlew bootRun --args='--mukbang.collection.run-on-startup=true'
```

## JAR 백그라운드 실행

JAR를 빌드합니다.

```bash
cd /Users/dongjun/recommand-food-app/batch
./gradlew bootJar
```

빌드 결과 JAR를 백그라운드에서 실행합니다. 작업 디렉터리를 `batch`로 두어야 `application.yml`의 `../seed/food-category-seed.json`와 `../logs/batch/recommend-food-batch.log` 경로가 정상 해석됩니다.

```bash
cd /Users/dongjun/recommand-food-app/batch
mkdir -p ../logs/batch
nohup java -jar build/libs/recommend-food-batch-0.0.1-SNAPSHOT.jar > /dev/null 2>&1 &
```

애플리케이션 로그는 Logback rolling policy로 관리합니다.

```yaml
logging.file.name: ../logs/batch/recommend-food-batch.log
logging.logback.rollingpolicy.max-file-size: 10MB
logging.logback.rollingpolicy.max-history: 30
logging.logback.rollingpolicy.total-size-cap: 1GB
```

로그를 확인합니다.

```bash
tail -f /Users/dongjun/recommand-food-app/logs/batch/recommend-food-batch.log
```

실행 중인 배치 프로세스를 확인합니다.

```bash
ps -ef | grep 'recommend-food-batch-0.0.1-SNAPSHOT.jar' | grep -v grep
```

또는 PID만 확인합니다.

```bash
pgrep -fl 'recommend-food-batch-0.0.1-SNAPSHOT.jar'
```

배치 애플리케이션을 종료합니다. 먼저 일반 종료 신호를 보냅니다.

```bash
kill <PID>
```

종료 여부를 다시 확인합니다.

```bash
pgrep -fl 'recommend-food-batch-0.0.1-SNAPSHOT.jar'
```

일반 종료로 멈추지 않을 때만 강제 종료합니다.

```bash
kill -9 <PID>
```

현재 설정은 `spring.batch.job.enabled=false`입니다. Spring Boot 기본 Job runner는 빈 JobParameters로 실행되어 이미 완료된 JobInstance를 다시 실행하지 않을 수 있으므로 사용하지 않습니다. 기동 직후 1회 실행이 필요한 경우에만 `mukbang.collection.run-on-startup=true`를 실행 옵션으로 넘깁니다.

## 테스트

```bash
cd batch
./gradlew test
```
