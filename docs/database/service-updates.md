# 서비스 업데이트 내역 운영

## 스키마 배포

Backend 전용 테이블이며 common-module과 Batch는 사용하지 않는다.
`V10__create_service_updates.sql`을 기존 Flyway 배포 절차로 **Backend 배포 전에** 적용한다.
애플리케이션은 Flyway 기본 비활성·운영 Hibernate `ddl-auto=validate`를 유지하므로
실행만으로 테이블이 생성되지 않는다. 이미 적용한 마이그레이션은 수정하지 않는다.

- `service_updates`: 요약, 선택 앱 버전, UTC 공개 시각.
- `service_update_changes`: 부모 ID와 0부터 연속적인 표시 순서, 영역, 설명.
- `(published_at, id)` 인덱스는 공개 범위와 최신순 커서 정렬 지원.
- 변경 테이블 PK `(update_id, change_order)`는 부모 조회·순서·중복 방지 지원.
- 외래 키는 없는 업데이트에 대한 설명 등록 차단. 영역은 APP/SERVER/FOOD로 제한.

V10 후 `V11__register_initial_update_history.sql`도 적용하면 기존 `main`에 포함된
1.0.0·1.0.1·1.0.2의 주요 변경이 초기 내역으로 등록된다. V11은 기존 레코드를 수정하지 않으며
오래된 버전부터 추가해 같은 공개 시각에서도 최신 버전이 먼저 표시되도록 한다.
공식 스토어 출시일은 저장소에서 확인되지 않아 과거 커밋 날짜를 출시일로 기록하지 않는다.
초기 3개 내역의 `published_at`은 회고 내역 공개 기준일인 **한국 시간 2026-11-12 00:00**
(UTC 2026-11-11 15:00)이며, 화면에서도 **내역 공개일**로 표시한다.

| 버전 | 초기 내역 | 저장소 근거 |
| --- | --- | --- |
| 1.0.0 | 추천 조건·검색·좋아요·룰렛, 음식·레시피·먹방, 로그인·동의 관리 | `6295875`의 버전 변경 전 기능을 `README.md`·구현과 대조한 기준 버전 요약 |
| 1.0.1 | 최근 추천 중복 감소, 오류 안내 개선 | `e10328e`, `79bb170`, 버전 변경 `6295875` |
| 1.0.2 | 좌우 추천 카드·미리보기·중앙 확대, 새 버전 안내 | `e345b65`, `270ffd9`, `987b198`, 버전 변경 `8f1265f` |

초기 내역은 확인한 기존 코드의 사용자 기능 요약이며 실제 스토어 승인·공개 시각이나
특정 환경 배포 완료를 입증하는 자료가 아니다. 아직 커밋하지 않은 업데이트 내역 화면 자체와
운영 반영 여부가 불명확한 음식 추가 수량은 포함하지 않는다.
이후에는 운영 반영이 확인된 변경을 사용자 관점으로 요약해 새 데이터 마이그레이션으로 등록한다.

## 등록 예시

다음은 형식 예시이며 운영에서 그대로 실행할 출시 기록이 아니다.
향후 배포에서 등록할 실제 내역은 새로운 버전의 데이터 마이그레이션으로 추가한다.
등록은 한 트랜잭션으로 부모·설명을 함께 넣는다. SQL 문자열은 파라미터 바인딩하거나
검토한 리터럴로 사용하고 실제 운영 식별자·민감한 정보는 저장하지 않는다.

```sql
START TRANSACTION;
INSERT INTO service_updates (title, app_version, published_at)
VALUES ('새로운 음식이 추가되었어요', NULL, '2026-11-12 00:00:00.000000');
SET @new_update_id = LAST_INSERT_ID();
INSERT INTO service_update_changes (update_id, change_order, category, description)
VALUES
  (@new_update_id, 0, 'SERVER', '음식 추천 기능 개선'),
  (@new_update_id, 1, 'FOOD', '새로운 음식 추가');
COMMIT;
```

공개 시각 리터럴은 UTC다. 한국 시간 2026-11-12 09:00은 위 예시의 UTC 시각에 해당한다.
실제 앱 출시와 함께하는 항목은 `app_version`에 공개 버전(예: `1.0.3`)을 지정한다.
미래 시각은 예약 공개되므로 해당 시각까지 API에 노출되지 않는다.
한 내역에는 최소 하나의 설명을 넣고 `change_order`는 0부터 빈틈없이 등록한다.
제목은 200자, 버전은 50자, 설명은 항목당 2000자까지다. 앱·서버·음식 설명을 한 내역에 혼합할 수 있다.

공개 후 ID·공개 시각은 유지하고 후속 변경은 새 내역으로 추가한다.
Backend 롤백 시에는 새 테이블을 남겨 두어 데이터를 보존한다.

## 검증

`UpdateRepositoryMySqlIntegrationTest`는 Testcontainers MySQL 8.4에서 실제 Flyway
마이그레이션, Hibernate 매핑 검증, UTC 마이크로초 공개 경계, 동일 시각 ID 순서,
후속 페이지, 설명 정렬과 DB 제약 및 초기 내역의 서비스 응답을 검증한다.
`InitialUpdateHistoryMigrationMySqlIntegrationTest`는 V10 DB에서 V11 적용 후
기존 내역 보존, 세 버전의 순서·공개일·상세 목록과 재실행 시 중복 미등록을 검증한다.
Docker 없이 건너뛴 결과는 MySQL 검증 성공으로 간주하지 않는다.
운영 데이터 증가 시에는 [인덱스 추적성](repository-index-traceability.md)을 참고해
실제 분포에서 실행 계획과 응답 크기를 확인한다.
