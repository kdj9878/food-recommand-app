# AGENTS.md

이 파일은 이 저장소에서 Codex와 에이전트가 따라야 할 프로젝트 작업 지침입니다.

## 프로젝트 개요

- Flutter 앱: 루트 프로젝트, 주요 소스는 `lib/`
- 백엔드: `backend/`, Spring Boot + Spring Modulith
- 배치: `batch/`, Spring Batch
- 공통 JPA 엔티티: `common-module/`
- 시드 데이터: `seed/`

## 포니테일 적용 정책

- 코딩 작업에는 설치된 포니테일 스킬을 사용하고 작업 목적에 따라 강도를 선택한다.
- 기능 추가, 버그 수정, API·DB·인증·개인정보 관련 동작 변경은 `lite`를 적용한다.
- 외부 동작을 유지하는 리팩터링과 코드 단순화는 `full`을 적용한다.
- `ultra`는 사용자가 명시적으로 요청한 경우에만 적용한다.
- 목적이 섞여 있거나 불명확하면 `lite`를 적용한다.
- 각 새 작업에서 강도를 다시 선택하고 이전 작업의 강도를 자동 계승하지 않는다.
- 사용자가 강도 또는 비활성화를 명시하면 해당 요청을 우선한다.
- 과도한 설계 검토는 `ponytail-review`, 저장소 전체 복잡성 점검은 `ponytail-audit`를 사용하며, 검토 요청만으로 코드를 수정하지 않는다.
- 단순 설명, 번역, 문서 작성 등 비코딩 작업에는 적용하지 않는다.
- 포니테일의 최소 구현 원칙으로 이 문서의 테스트, 커버리지, 보안, 모듈 경계, API 계약, 마이그레이션 및 문서화 요구사항을 축소하지 않는다.
- 작업 시작 안내에 선택한 스킬과 강도를 짧게 명시한다.

## 기본 명령

```bash
flutter analyze
flutter test

cd backend
./gradlew test

cd ../batch
./gradlew test

cd ../common-module
./gradlew check
```

Gradle은 로컬 `~/.gradle` 접근이 필요할 수 있으므로 샌드박스에서 실패하면 승인 후 다시 실행한다.

### 변경 범위별 검증

- Flutter 변경: `flutter analyze`, `flutter test`
- Backend 변경: `cd backend && ./gradlew test`
- Batch 변경: `cd batch && ./gradlew test`
- `common-module` 변경: `cd common-module && ./gradlew check` 후 Backend와 Batch 테스트

Backend와 Batch는 Gradle composite build로 `common-module`을 참조하지만 각 모듈 테스트가 `common-module`의 테스트를 대신하지 않는다.

### 기술 버전 및 실행 도구

- Java 모듈은 Java 21 toolchain을 기준으로 작성한다.
- Flutter와 Dart 버전은 `pubspec.yaml`의 SDK 제약을 따른다.
- Gradle 명령은 시스템 Gradle이 아닌 각 모듈의 `./gradlew` wrapper로 실행한다.
- 서버 모듈 전체 검증은 CI와 동일한 루트의 `./scripts/verify-server.sh`를 사용한다.

## 아키텍처 경계

- Backend의 Spring Modulith 모듈 경계를 유지하고 다른 도메인의 `internal` 패키지를 직접 참조하지 않는다.
- 모듈 간 연동에는 해당 모듈이 공개한 API, 이벤트 또는 공개 타입을 사용한다.
- `common-module`에는 Backend나 Batch 한쪽에만 필요한 애플리케이션·웹·배치 로직을 추가하지 않는다.
- `common-module` 변경 시 Backend와 Batch 양쪽의 컴파일, 매핑 및 동작 영향을 검토한다.

## 용어

- 음식 분류 UI/DB/API 명칭은 `요리 유형`, `cuisineType`, `cuisine_type`을 사용한다.
- `country` 명칭은 새 코드에 추가하지 않는다.
- API에는 음식 영문명 `englishName`을 노출하지 않는다. 영문명은 DB 내부 값과 이미지 URL 생성에 사용한다.

## 배치 메모

- 먹방 수집 Job: `mukbangVideoCollectionJob`
- 검색 결과 정리 Job: `mukbangSearchResultRetentionJob`
- 각 스케줄 Job의 실행 여부는 `batch/.env` 또는 환경변수의 Job별 `*_ENABLED` 값으로 제어한다. 미설정 시 기본값은 `true`다.
- `spring.batch.job.enabled=false`는 유지하고, Job 실행은 각 전용 Scheduler와 Launcher를 사용한다.
- `mukbang_search_results` retention은 chunk 단위 삭제와 `REQUIRES_NEW` 트랜잭션을 사용한다.
- retention 인덱스:

```sql
idx_mukbang_search_result_retention
ON mukbang_search_results (cuisine_type, food_name, query, result_order, id)
```

배치 Job의 상세 설정과 실행 방법은 `batch/README.md`를 기준으로 확인한다.

## 문서 및 데이터베이스

### 다이어그램 작성

- 이 프로젝트의 아키텍처, 기능 흐름, 시퀀스, ERD, 배포 등 다이어그램을 새로 만들거나 수정할 때는 반드시 설치된 `drawio-skill`을 먼저 읽고 사용한다. 저장소 문서와 Notion·포트폴리오 문서에도 동일하게 적용한다.
- 사용자가 다른 도구나 형식을 명시하지 않으면 편집 가능한 `.drawio` 원본을 로컬에 보존하고 문서에는 PNG 이미지를 제공한다. Mermaid 코드 블록만으로 완료하지 않는다.
- 기존 다이어그램과 원본을 먼저 확인하고, 같은 내용을 중복 제작하기보다 필요한 범위를 수정하거나 재사용한다.
- 스킬의 구조 검증과 내보낸 이미지의 시각 검수를 마친 뒤 문서에 반영한다. Notion·포트폴리오에는 이미지와 설명만 수록하며, draw.io 원본은 사용자가 요청한 경우에만 첨부한다. 관련 없는 본문·첨부는 보존한다.
- 최종 문서의 본문·캡션·편집 기록에는 사용한 에이전트 스킬 이름이나 다이어그램 제작 도구 안내를 기재하지 않는다. 사용자가 해당 정보를 요청한 경우에만 포함한다.

### 문서 및 스키마 변경

- 문서는 실제 변경으로 기존 설명이 부정확해지거나 필요한 계약·사용법·운영 절차가 달라지는 경우에만 수정한다. 관련 파일이라는 이유만으로 README, API 문서, 데이터베이스 문서를 일괄 수정하거나 새 설명 문서를 추가하지 않는다.
- HTTP API를 추가하거나 URL·요청·응답 구조·상태 코드·인증·처리 규칙 등 계약을 변경하면 `docs/api/<module>/`의 엔드포인트 문서와 해당 모듈 `README.md`에서 영향을 받는 부분만 수정한다.
- 음식 카테고리·이름 등 시드 데이터나 옵션 값만 변경하고 API 계약·스키마·운영 절차가 유지되면 시드, 필요한 마이그레이션, 테스트와 `seed/FOOD_CATALOG.md`만 갱신한다. 값 변경 자체를 API 계약 변경으로 간주하지 않는다.
- 문서 검토 지침은 항상 문서 수정을 요구하는 것이 아니다. 검토 결과 기존 내용이 유효하면 그대로 유지하고, 사용자가 문서 변경 범위를 지정하면 해당 범위를 우선한다.
- 개인정보 동의 동작을 변경하면 `docs/privacy/` 정책 문서도 함께 검토한다.
- `HISTORY_USAGE_CONSENT_POLICY_VERSION`은 Backend와 Batch에 동일한 값으로 배포한다.
- JPA 엔티티나 인덱스를 변경하면 운영 DB 마이그레이션 필요 여부와 `docs/database/`의 관련 문서를 확인한다.
- 운영 환경은 Hibernate `ddl-auto=validate`를 사용하므로 애플리케이션이 스키마를 자동 변경한다고 가정하지 않는다.
- 운영 스키마 변경은 Flyway 마이그레이션으로 작성하고 이미 적용된 기존 마이그레이션 파일은 수정하지 않는다.
- 새 스키마 변경은 새로운 버전의 마이그레이션 파일로 추가한다.
- MySQL 전용 문법, 잠금 또는 인덱스 동작이 포함된 변경은 H2 테스트 통과만으로 검증 완료로 간주하지 않는다.
- 인덱스를 추가하거나 변경할 때 실제 조회 조건, 조인, 정렬 순서와 기존 인덱스 중복 여부를 함께 검토한다.

## 시간 처리

- DB에 저장하거나 DB 조회 조건으로 전달하는 시각은 UTC 기준 `Instant`를 사용한다.
- 현재 시각에 의존하는 서비스와 배치 로직에는 가능하면 `Clock`을 주입한다.
- 테스트에서는 `Clock.fixed(...)` 또는 명시적인 `Instant`를 사용하고 결과가 실행 시각에 따라 달라지는 `Instant.now()` 사용을 피한다.
- `LocalDateTime.now()`와 같이 서버 기본 시간대에 의존하는 코드를 사용하지 않는다.
- 지역 날짜 계산이 필요하면 요구사항에 맞는 `ZoneId`를 코드에 명시하고 UTC `Instant`로 변환한 뒤 Repository에 전달한다.
- `@Scheduled`에는 실행 기준 시간대를 `zone` 속성으로 명시한다.

## 테스트 원칙

- 동작을 변경하거나 오류를 수정하면 정상 경로와 주요 실패·경계 조건의 회귀 테스트를 함께 추가하거나 수정한다.
- 변경한 코드의 테스트 커버리지는 항상 합리적으로 달성 가능한 최대 수준으로 유지한다. 검증을 마치기 전에 관련 모듈의 커버리지 보고서와 미커버 라인을 확인하고, 실행 가능한 정상·실패·경계 경로가 남아 있으면 테스트를 보강한다.
- 전체 커버리지 수치만 보고 검증 완료로 판단하지 않는다. 변경된 핵심 흐름의 미커버 원인을 분석하고, 테스트로 실행하기 어려운 플랫폼 연동·방어 코드·생성 코드는 사유와 남은 위험을 결과에 명시한다.
- 커버리지 수치만 높이기 위해 구현을 그대로 반복하거나 의미 없는 단언만 포함한 테스트를 추가하지 않는다. 테스트는 사용자 동작, 상태 변경, 외부 요청, 오류 복구 또는 중요한 계약을 검증해야 한다.
- Repository 쿼리를 변경하면 해당 Repository 테스트를 실행한다.
- MySQL 문법, 잠금, 트랜잭션 격리 또는 인덱스 동작이 검증 대상이면 Testcontainers 기반 MySQL 통합 테스트를 사용한다.
- 테스트 데이터의 시각은 고정값을 사용해 테스트를 결정적으로 유지한다.
- 공통 모듈 변경 후 `common-module` 검사뿐 아니라 Backend와 Batch 테스트도 실행한다.

## API 계약

- 오류 응답은 기존 `ApiErrorResponse` 형식과 `GlobalExceptionHandler` 처리 흐름을 유지한다.
- 인증이 필요한 API는 기존 인증 필터와 사용자 식별 흐름을 재사용한다.
- HTTP 상태 코드, URL, 요청 또는 응답 구조를 변경하면 Flutter 호출부, 관련 테스트와 `docs/api/` 문서를 함께 점검한다.
- JPA 엔티티를 API 요청이나 응답에 직접 노출하지 않고 전용 request, response 또는 record 타입을 사용한다.

## Javadoc, dartdoc 및 JSDoc

- Java의 공개 API, 모듈 경계 인터페이스와 이해하기 어려운 비즈니스 규칙에는 목적, 계약, 제약을 설명하는 Javadoc을 작성한다.
- 구현을 그대로 반복하는 설명이나 getter, 단순 DTO/record에 기계적인 Javadoc을 추가하지 않는다.
- 파라미터, 반환값, 예외에 중요한 계약이 있으면 `@param`, `@return`, `@throws`를 실제 동작과 일치하게 유지한다.
- 코드만으로 선택 이유가 드러나지 않는 `if`/`else if`/`else` 분기에는 비즈니스 의도를 인라인 주석으로 작성한다. 자명한 분기나 조건식을 그대로 반복하는 주석은 추가하지 않는다.
- 인라인 주석은 문장 끝에 `한다.`, `처리한다.` 같은 서술형 종결 표현을 사용하지 않고 짧은 명사형 또는 구문형으로 작성한다.
- Java 코드 변경 후 해당 모듈에서 `./gradlew javadoc`을 실행해 잘못된 태그, 링크와 HTML을 검증한다. 누락 문서는 현재 `Xdoclint:all,-missing` 설정에 따라 실패 대상이 아니다.
- Flutter/Dart의 공개 API, 복잡한 상태 변경, 부작용 또는 호출 계약이 있는 함수·메서드에는 `///` dartdoc을 작성한다. 자명한 비공개 helper, 단순 UI 조립 함수, 익명 함수와 콜백은 제외한다. JavaScript용 JSDoc 문법(`@param`, `@returns`)을 Dart 코드에 사용하지 않는다.
- dartdoc에도 `한다.`, `입니다.`, `됩니다.`, `반환합니다.` 같은 서술형 종결 표현을 사용하지 않고 짧은 명사형 또는 구문형으로 작성한다.
- dartdoc 첫 문장은 기능의 목적을 요약하고, 파라미터는 `[parameterName]`, 반환값은 반환 조건과 의미가 드러나는 문장으로 설명한다. 호출자가 알아야 하는 예외, 비동기 완료 시점, 상태 변경, 콜백 실행 조건과 무시되는 입력도 실제 동작과 일치하게 기록한다.
- `build`, `createState`, 생명주기 override와 인터페이스 구현 메서드는 구현 고유의 계약이나 부작용이 있을 때 dartdoc을 작성하고 상위 계약을 그대로 반복하지 않는다.
- Flutter 코드 변경 후 `flutter analyze`로 잘못된 문서 참조와 정적 분석 오류를 검증하고 `flutter test`를 실행한다.
- 현재 프로젝트에는 JavaScript/TypeScript 소스와 JSDoc 생성 도구가 없다. 향후 도입하면 공개 함수, 타입과 외부 연동 경계에 JSDoc을 작성하고 프로젝트의 `package.json`에 검증 또는 문서 생성 스크립트를 먼저 정의한다.
- JSDoc의 타입 설명은 TypeScript 타입과 중복하지 말고, 런타임 제약, 부작용, 오류 조건 등 타입만으로 드러나지 않는 계약을 중심으로 작성한다.

## 편집 원칙

- 기존 사용자 변경을 되돌리지 않는다.
- 수동 파일 편집은 `apply_patch`를 사용한다.
- 검색은 `rg`를 우선 사용한다.
- 문서에 민감한 실제 `.env` 값은 적지 않는다.
- `.env`, 인증서, 토큰, 운영 비밀번호와 실제 운영 식별자를 코드, 문서, 테스트 데이터 또는 로그에 추가하지 않는다.
- `.env`, `.env.*`, 인증서, 개인키, keystore, 서비스 계정 파일과 환경별 로컬 설정은 Git 추적 여부와 관계없이 보존 대상 중요 파일로 취급한다.
- 중요 파일은 사용자의 명시적인 요청 없이 삭제, 이동, 이름 변경, 초기화, 내용 비우기 또는 전체 덮어쓰기를 하지 않는다. 템플릿 생성, 정리, 재설정과 같은 작업도 기존 파일의 존재 여부를 먼저 확인하고, 파일이 있으면 보존한다.
- 중요 파일의 변경이 필요한 경우 민감한 값을 출력하지 않은 채 대상과 변경 범위를 먼저 확인하고, 필요한 항목만 최소한으로 수정한다. 기존 값을 알 수 없거나 복구 가능성을 보장할 수 없으면 작업을 중단하고 사용자에게 확인한다.
- `.gitignore`에 포함되거나 Git 상태에 나타나지 않는다는 이유로 중요 파일을 불필요하거나 재생성 가능한 파일로 간주하지 않는다.
- 자동 생성 파일을 직접 수정하기 전에 생성 원본이나 생성 명령을 수정할 수 있는지 확인한다.
- `firebase_options_*.dart` 등 환경별 설정 파일을 변경할 때 개발·운영 환경 값이 섞이지 않았는지 확인한다.

## Git 커밋

- 커밋 제목은 `<type>(<scope>): <한국어 요약>` 형식을 사용하며 `scope`를 반드시 작성한다.
- `type`과 `scope`는 소문자 영문, 콜론 뒤 제목과 커밋 본문은 한국어로 작성한다.
- 허용 `type`:
  - `feat`: 사용자 또는 운영 기능 추가
  - `fix`: 오류 수정
  - `refactor`: 외부 동작을 바꾸지 않는 구조 개선
  - `test`: 테스트 추가 또는 수정
  - `docs`: 문서만 변경
  - `chore`: 기능과 무관한 유지보수 또는 도구 설정
  - `ops`: 배포, 관측, 운영 자동화 변경
- 기본 `scope`:
  - `app`: Flutter 앱 전반
  - `backend`: Backend 공통 또는 여러 Backend 모듈에 걸친 변경
  - `batch`: Spring Batch
  - `common`: 공통 JPA 엔티티와 `common-module`
  - `food`, `member`, `auth`, `likes`, `searchhistory`: 해당 Backend 도메인 또는 기능 모듈
  - `database`: 스키마, 인덱스와 데이터베이스 문서
  - `seed`: 음식 시드와 시드 처리 계약
  - `automation`: Codex 자동화와 자동화 스크립트
  - `assets`: 이미지 등 정적 자산
  - `build`: 빌드, 의존성, CI와 개발 도구 설정
  - `project`: 저장소 루트 또는 세 개 이상의 영역에 걸친 변경
- 목록에 없는 scope가 변경 영역을 더 정확히 표현하면 기존 명명 방식과 충돌하지 않는 소문자 영문으로 추가할 수 있다.
- `privacy`는 현재 모듈명이 아니므로 scope로 사용하지 않는다. 개인정보 동의 변경은 실제 영향 영역에 따라 `member`, `auth` 또는 `app`을 사용하고, 여러 영역에 걸친 정책 문서 변경은 `project`를 사용한다.
- 여러 영역을 함께 변경하더라도 커밋의 핵심 목적을 나타내는 scope 하나만 사용한다. 핵심 영역을 정하기 어려운 횡단 변경은 `project`를 사용한다.
- 제목은 변경 목적이 드러나는 간결한 한국어 명사형으로 작성하고 마침표를 붙이지 않는다.
- 본문이 필요하면 한국어 bullet로 변경 이유, 주요 동작과 검증 사항을 작성한다.
- 예시:
  - `feat(food): 음식 이미지 추천 기능 추가`
  - `fix(app): 정책 전문 이동 범위 수정`
  - `refactor(seed): 요리 유형별 시드 관리 구조 통합`
  - `test(batch): 먹방 수집 재시도 시나리오 추가`
  - `docs(automation): 음식 이미지 생성 운영 절차 문서화`
  - `chore(build): 로컬 검토 산출물 제외 설정 추가`
- 커밋하기 전에 제목의 type, scope, 한국어 요약과 본문 언어가 규칙을 만족하는지 확인한다.

## Git 브랜치와 Pull Request

- `main`은 운영 배포 기준 브랜치, `develop`은 다음 운영 배포를 준비하는 통합 브랜치다.
- 일반 작업과 커밋은 `develop`에서 직접 진행한다.
- 사용자가 명시적으로 별도 브랜치 생성을 요청하지 않으면 작업 브랜치를 생성하거나 전환하지 않는다.
- 별도 작업 브랜치를 생성할 때는 작업 목적에 따라 다음 이름 규칙을 사용한다.
  - Feature(새로운 기능 개발): `feature/기능명` 또는 `feat/기능명`
  - Bugfix(일반적인 버그 수정): `bugfix/버그명` 또는 `fix/버그명`
  - Hotfix(운영 환경의 긴급 수정): `hotfix/버그명`
- 현재 브랜치가 `develop`이 아닌 경우 기존에 사용자가 승인한 작업 브랜치라면 해당 브랜치에서 계속 작업한다. 대상 브랜치가 불명확하면 임의로 브랜치를 만들거나 변경하지 않고 작업 전 사용자에게 확인한다.
- 이미 `develop`에 커밋된 변경의 운영 반영을 요청받으면 새 작업 브랜치로 옮기지 않고 `develop`을 push한 뒤 `develop -> main` PR을 생성한다.
- `develop -> main` PR에는 현재 `origin/main..develop`의 모든 커밋이 포함된다. PR 생성 전 `git log --oneline origin/main..develop`과 GitHub 비교 화면의 base, head, 커밋 수를 확인한다.
- Git push의 대상은 PR이 아니라 원격 브랜치다. "PR에 push한다"거나 브랜치 push가 특정 PR을 갱신한다고 상태 확인 없이 표현하지 않는다.
- 기존 PR에 후속 커밋이 포함되는지 판단하기 전에 `git fetch origin`과 GitHub PR 화면 또는 API로 해당 PR이 `OPEN`, `MERGED`, `CLOSED` 중 어느 상태인지 확인한다.
- PR이 `OPEN`일 때만 같은 head 브랜치 push가 해당 PR에 포함된다. 이미 `MERGED` 또는 `CLOSED`인 PR은 이후 head 브랜치 push로 변경되지 않는다.
- `develop -> main` PR이 병합된 뒤 `develop`에 새 커밋을 push했다면 기존 PR 갱신으로 간주하지 않고, `origin/main..origin/develop`에 새 커밋만 남는지 확인한 후 새로운 `develop -> main` PR을 생성한다.
- 사용자가 "PR 생성"을 요청했을 때 현재 브랜치와 의도한 base/head가 불명확하면 push 전에 대상 브랜치를 확인한다. 임의로 새 브랜치를 만들어 push하지 않는다.
- 사용자가 "커밋 후 머지"라고 표현해도 로컬에서 `main`에 직접 병합하거나 `main`을 push하지 않는다. 커밋까지만 완료한 뒤 저장소 절차에 맞는 PR을 생성하고 검증을 기다린다.
- `main` 병합은 열린 `develop -> main` PR과 필수 CI 성공을 확인한 뒤 `./scripts/merge-pr.sh <PR 번호>`로만 수행한다. 사용자의 명시적인 병합 지시 없이 실행하지 않는다.
- push 또는 병합 직전에는 `git branch --show-current`, `git status --short`, 대상 브랜치와의 커밋 차이를 다시 확인하고 사용자에게 실제 수행할 head/base를 알린다.
- 잘못 push한 브랜치나 잘못 생성한 PR을 발견하면 추가 변경을 중단하고 원격 변경 여부를 먼저 보고한다. 원격 브랜치 삭제, PR 종료 또는 히스토리 수정은 사용자의 확인 후 수행한다.
