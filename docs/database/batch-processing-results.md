# 배치 실행별 업무 처리량

V18 마이그레이션은 `batch_step_processing_results`를 추가한다. Backend의 Flyway로
먼저 적용한 뒤 Batch와 운영 요약을 배포한다. Batch의 Hibernate 스키마 검증·업데이트는
JDBC 전용 테이블을 생성하지 않으므로 로컬 실행에서도 테이블을 별도로 준비해야 한다.
운영 Compose는 Backend health 정상 이후 Batch를 시작해 마이그레이션 완료를 기다린다.

| 컬럼 | 의미 |
|---|---|
| `step_execution_id` | 기본키, `BATCH_STEP_EXECUTION.STEP_EXECUTION_ID` 외래키 |
| `recording_status` | `RECORDING`, `COMPLETE`, `SKIPPED` |
| `metrics` | 허용된 지표 이름과 음수가 아닌 정수 건수 JSON |
| `skip_reason` | 작업 생략 사유 코드. 현재 `AGGREGATION_NOT_COMPLETED` |
| `created_at`, `updated_at` | UTC DATETIME(6) |

PK를 통해 Step과 결합하고 기존 Batch 메타데이터의 Job 실행 조건과 인덱스로 조회한다.
별도 시간 인덱스나 Job 이름·상태·시각의 복제는 없다. 회원·영상 식별자, 토큰, 오류
원문은 저장하지 않는다. Step 메타데이터가 삭제되면 FK의 `ON DELETE CASCADE`로
해당 결과도 삭제된다. 새 독립 보존 스케줄은 추가하지 않으며 Step 이력 보존 정책을 따른다.

## 기록과 트랜잭션

Step 시작 시 별도 트랜잭션으로 지표를 0으로 초기화한다. 동일 Step 실행의 반복 초기화는
기존 값을 보존한다. Step 문맥은 Spring Batch의 스레드 문맥을 사용하므로 비동기 작업으로
이관할 때는 별도 설계가 필요하다. 현재 잡들은 같은 스레드에서 동기적으로 처리한다.

업무 건수는 같은 트랜잭션의 잠금 조회 후 누적한다. 독립 삭제 chunk·회원 집계·Apple
개별 처리도 해당 업무 트랜잭션 안에서 누적하므로, 후속 실패 전에 커밋된 건수는 남고
롤백된 건수는 취소된다. 기록 실패는 업무 변경도 롤백시킨다. 먹방 선택 음식 수,
Apple 조회 작업 수와 예상 밖 오류 수는 관측 값으로 별도 커밋하며 성공 건수에 포함하지 않는다.

Step 완료 후 `COMPLETE`로 변경하며 선행 집계 기록이 없어 검색 이력 삭제를 생략하면
`SKIPPED`를 보존한다. 종료 기록 실패나 프로세스 강제 종료 시 `RECORDING`이 남을 수
있으며 운영 요약은 이를 완전한 결과로 간주하지 않는다. Spring Batch 상태가 실행 성공의
기준이며 `recording_status`는 처리량 기록의 완전성만 나타낸다.

## 지표 정의

지표는 키 이름으로 해석한다. 새 지표는 새 키로 추가하고, 기존 지표의 의미나 단위가
달라지면 새 이름을 사용한다. 보고서는 사용하는 지표의 값이 음수가 아닌 정수인지
검증하고, 알 수 없는 추가 키는 무시한다. 과거 기록에 없는 지표는 0건으로 간주하지
않고 `미집계`로 표시하며, 여러 실행 중 일부만 해당 지표를 기록했으면 확인된 건수와
누락 여부를 함께 표시한다.

| Step | JSON 지표 |
|---|---|
| `mukbangVideoCollectionStep` | `selectedFoods`, `processedFoods`, `upsertedVideos` |
| `mukbangSearchResultRetentionStep` | `deletedResults` |
| `foodSearchPreferenceConsentCleanupStep` | `cleanedMembers` |
| `foodSearchPreferenceAggregationStep` | `processedMembers`, `savedAggregates`, `consentExcludedMembers` |
| `foodRecommendationQualityAggregationStep` | `exposures`, `selections`, `savedAggregates` |
| `foodSearchHistoryRetentionStep` | `deletedExposures`, `deletedSelections`, `deletedSessions` |
| `foodRecommendationQualityRetentionStep` | `deletedAggregates` |
| `memberTombstoneRetentionStep` | `deletedMembers` |
| `memberRefreshTokenRetentionStep` | `deletedTokens` |
| `appleTokenRevocationStep` | `selectedJobs`, `succeeded`, `retryScheduled`, `exhausted`, `excluded`, `executionErrors` |
| `appleCredentialReencryptionStep` | `reencryptedCredentials` |

선호도 집계의 `processedMembers`는 동의 재검증으로 제외된 회원도 포함한다.
`consentExcludedMembers`로 그 부분을 구분한다. 품질 집계의 노출·선택 수는 집계 입력이며
저장 행 수와 다르다. 입력 0건이어도 유형별 집계 결과를 저장할 수 있다.
먹방의 `selectedFoods`는 선택 대상, `processedFoods`는 검색을 완료한 음식,
`upsertedVideos`는 음식-영상 연결 저장·갱신 건수다.

Apple 성공은 외부 성공 응답과 DB 삭제 커밋까지 완료된 건수다. 외부 호출과 DB 커밋은
분산 트랜잭션이 아니므로 외부 성공 후 DB 롤백은 성공 건수에 포함되지 않는다.
`excluded`는 조회 이후 상태·재시도 시각이 바뀌거나 사라진 작업이다.

운영 요약은 보고 구간 `[시작, 종료)` 안에 종료된 실행을 합산하고 실패·중단 실행은
별도로 표시한다. 재실행은 새 Step 실행 ID에 저장하므로 같은 데이터의 반복 처리가
합계에 포함될 수 있다. 결과가 없는 과거 실행은 미집계로 표시하며 소급 추정하지 않는다.
