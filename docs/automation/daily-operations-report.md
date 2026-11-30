# 매일 운영 요약 메일

운영 EC2의 systemd 타이머가 매일 **09:00 Asia/Seoul**에 직전 24시간의 운영 요약을 AWS SES로 발송한다. 로컬 PC나 관리 웹 실행 여부와 관계없이 동작하며, 보고서 본문을 관리 웹·Notion에 저장하지 않는다.

## 보고 범위와 판정

- 서비스: Backend, Batch, MySQL 컨테이너의 실행·health 상태.
- 백엔드: 보고 구간 내 Docker 콘솔 로그의 ERROR/FATAL 건수와 수집 실패·행 한도 초과 여부. health 정상과 오류 로그 없음은 별도로 판정한다.
- 배치: 먹방 수집·검색 결과 정리, 검색 선호도·추천 품질 집계, 검색 이력·추천 품질·탈퇴 표식·인증 감사 기록 정리, Apple 토큰 철회·자격 증명 재암호화.
- 각 배치의 최신 실행 시작 시각(초 단위 한국시간, 시작 시각 누락·실행 이력 없음은 `없음·확인 불가`), 최근 성공 시각, 구간 내 실패·중단 횟수, 완료 실행의 Step read/write/skip/rollback 합계.
- 구간 내 마지막 수집 시각이 갱신된 음식-영상 연결 행과 음식 수. 반복 갱신은 한 번만 계산하므로 API 호출 횟수나 수집 이벤트 총수가 아니다.
- 조회 시점의 Apple 철회 대기·재시도 소진 건수와 Batch의 보존 적체 gauge. gauge는 현재 프로세스의 마지막 측정값으로 재시작 시 초기화될 수 있다.

보고 구간은 `[전날 09:00, 당일 09:00)` 한국시간이다. 지연 실행도 가장 최근 09:00 경계의 하루를 조회하며, 서버가 여러 날 중지됐어도 밀린 날짜 전체를 소급 발송하지 않는다. 서비스·대기·적체와 최근 배치 상태는 실제 조회 시점 값이고 구간 통계와 구분한다.

실행 컨테이너의 활성화·cron 환경변수를 허용 목록으로 조회한다. 미설정 값은 저장소 기본값을 사용한다. 설정 파일·JVM 인자로 환경변수를 별도 덮어쓰는 배포는 이 수집 방식과 일치하는지 먼저 확인한다. 매일 고정 시각, 매분, `*/N`분 cron을 지원하며 그 외 표현식은 정상으로 추정하지 않고 확인 불가로 표시한다. 예정 시각 후 10분 유예를 적용하고 비활성·실행 중·미실행·실패·조회 불가를 구분한다. 실행 중, 적체, 재시도 소진 또는 조회 실패가 있으면 제목에 `확인 필요`를 표시한다.

모든 Batch Scheduler와 보고서의 배치 예정 시각 판정은 `Asia/Seoul`을 사용한다. 검색 선호도 집계의 기본 cron `0 0 5 * * *`는 한국시간 새벽 05:00이며 JVM·컨테이너 기본 시간대와 무관하다. 메일에는 배치 예약 시간대와 실행 이력 시간대를 함께 표시한다.

Spring Batch 메타데이터 DATETIME의 `OPS_REPORT_METADATA_TIME_ZONE`은 별도로 설정한다. 현재 운영 JDBC URL의 `serverTimezone=Asia/Seoul`과 실제 DB 이력 조회에서 메타데이터가 한국시간 기준인 것을 확인했으므로 운영 값은 `Asia/Seoul`이다. `OPS_REPORT_BATCH_TIME_ZONE`은 이전 환경 파일과의 호환을 위해 보존하되 예약 판정에는 사용하지 않고, 메타데이터 시간대가 미설정일 때만 해석 fallback으로 사용한다(두 설정 모두 미설정이면 메타데이터는 `UTC`). 기존 환경 파일을 덮어쓰거나 해당 값을 바꾸지 않아도 예약 판정은 한국시간으로 동작한다. 잘못된 해석으로 실행 이력이 조회 시각보다 1분 이상 미래가 되면 확인 불가로 표시한다. 음식 수집 시각 조회는 UTC를 사용하며 메일 표시와 타이머는 항상 한국시간이다.

MySQL 8의 읽기 전용 트랜잭션과 일관된 스냅샷을 사용하며 조회 제한 시간은 5초다. 실행 이력은 최신 실행·최근 성공·보고 시작 이후 실행/종료·미종료 실행을 대상으로 최대 20,000개까지 읽고, 초과하면 확인 불가로 보고한다. DB 스키마나 애플리케이션 API는 변경하지 않는다.

## 활성화 준비

1. EC2에 Python 3.9 이상과 시간대 데이터, AWS CLI v2, Docker가 있어야 한다. Compose 프로젝트 이름은 앱 `recommend-food-app`, 인프라 `recommend-food-infra`를 기준으로 한다.
2. 배포 리전의 SES에서 사용할 발신 주소를 인증한다. 발신·수신에 같은 개발자 주소를 사용하도록 결정됐으며 실제 주소는 저장소에 기록하지 않는다. SES sandbox에서는 수신 주소도 인증 대상이므로 같은 주소 인증으로 충족할 수 있다. [SES 주소·도메인 인증 안내](https://docs.aws.amazon.com/ses/latest/dg/verify-addresses-and-domains.html).
3. [발송 정책 템플릿](../../deploy/operations-report-send-policy.json)의 리전·계정·인증 발신 주소·수신 주소 자리표시자를 바꿔 **EC2 인스턴스 역할**에 연결한다. 일반 요약의 `ses:SendEmail`과 Raw 진단 첨부의 `ses:SendRawEmail`을 모두 허용한다. 기존 역할에 전자만 허용돼 있으면 기존 identity·발신·수신 제한을 유지해 후자를 추가한다. 코드 배포만으로 IAM 정책이 변경되지는 않는다. 도메인 identity를 인증했다면 Resource의 identity ARN은 인증한 도메인을 사용하고 발신 주소 조건은 실제 메일 주소로 제한한다. GitHub 배포 역할에는 SES 발송 권한이 필요하지 않다.
4. GitHub `production` Environment에 아래 설정을 등록한 뒤 기존 서버 배포 절차로 반영한다.

| 종류 | 이름 | 값 |
| --- | --- | --- |
| Secret | `OPS_REPORT_FROM_EMAIL` | 인증된 개발자 발신 주소 |
| Secret | `OPS_REPORT_TO_EMAIL` | 같은 개발자 수신 주소 |
| Variable | `OPS_REPORT_ENABLED` | 준비 후 `true`, 기본 `false` |
| Variable | `OPS_REPORT_BATCH_TIME_ZONE` | 이전 설정 호환용. 메타데이터 시간대 미설정 시 fallback, 기본 `UTC`. 예약 판정은 항상 `Asia/Seoul` |
| Variable | `OPS_REPORT_METADATA_TIME_ZONE` | 메타데이터 저장 시간대, 현재 운영 `Asia/Seoul` (미설정 기본 `UTC`) |

SES 리전은 워크플로의 `AWS_REGION`과 같다. 주소는 SSM 설치 명령을 통해 EC2의 `/etc/recommend-food/operations-report.env`에 권한 `0600`으로 저장된다. 이 파일에는 주소·리전·시간대만 두고 DB 비밀번호나 AWS 키는 저장하지 않는다. SSM 명령 이력을 읽는 권한도 제한한다. 서비스는 개인 AWS 설정 파일을 읽지 않고 EC2 역할을 사용한다.

배포가 보고서와 설치 스크립트를 `/opt/recommend-food/app/`에 설치한 뒤 전용 service/timer를 활성화한다. 기존 환경 파일이나 unit 내용이 다르면 덮어쓰지 않고 실패한다. 설정을 바꾸려면 해당 파일의 필요한 항목을 직접 수정하고 재배포한다. 설치 중 `Persistent=true` 타이머가 지난 예약을 감지하면 보고서가 실행될 수 있다.

## 운영 확인과 중지

서버에서 다음 명령으로 예약과 실행 결과를 확인한다.

```bash
sudo systemctl list-timers recommend-food-operations-report.timer
sudo systemctl status recommend-food-operations-report.service
sudo journalctl -u recommend-food-operations-report.service --since today
```

발송 없이 실제 서버 조회 결과만 확인하려면 다음을 사용한다. 현재 운영 시간대 기준의 예시다.

```bash
sudo env OPS_REPORT_METADATA_TIME_ZONE=Asia/Seoul python3 /opt/recommend-food/app/daily-operations-report.py
```

설정된 수신함까지 확인할 최초 실제 발송은 service를 실행한다. 이는 그날 보고서를 실제 발송하므로 같은 날 예약 발송은 중복 방지 기록에 따라 건너뛴다.

```bash
sudo systemctl start recommend-food-operations-report.service
```

`sent`는 SES가 MessageId로 접수했다는 뜻이며 수신함 도착을 보장하지 않는다. 최초 발송 후 수신함·스팸함까지 확인한다. 일별 상태는 `/var/lib/recommend-food-operations-report/YYYY-MM-DD.json`에 보관한다. DB 접속은 MySQL 컨테이너 내부 환경을 사용하며 호스트에 비밀번호를 복사하지 않는다.

### 비정상 종료 배치 진단 메일

매일 보고서 실행 시 `FAILED`, `STOPPED`, `ABANDONED`, `UNKNOWN` 실행이 있으면 같은 수신자에게 별도 진단 메일을 발송한다. 보고 구간의 비정상 종료 실행과, 구간 밖이어도 최신 실행이 비정상 종료인 Job을 포함한다. 이후 성공한 실행이 있어도 보고 구간 내 실패는 진단에 남긴다. 실행 중·미실행·조회 불가는 종료 실패로 간주하지 않으며 요약에서 확인한다. 즉시 실패 알림은 아니며 기존 09:00 예약을 사용한다.

`batch-failures.json` 첨부에는 Job 이름·표시명, 실행 ID·상태·시각·메타데이터 시간대, Job과 각 Step의 `EXIT_MESSAGE`, Step 처리·rollback 건수, 같은 실행 시간대의 최초 예외 후보를 기록한다. Step 생성 전 실패는 Job 오류로 확인하며, Step 또는 로그 조회 실패는 명시하고 수집한 나머지 정보는 보존한다. 요약의 처리 건수는 여전히 완료 실행만 합산한다.

원본 오류의 자유 형식 메시지에는 사용자 식별자·토큰·SQL 값이 포함될 수 있어 보내지 않는다. `EXIT_MESSAGE`와 예외 로그에서는 예외 타입과 Java 스택 위치만 추출한다. 로그는 현재 Batch 컨테이너의 Docker stdout/stderr 마지막 10,000행에서 실행 시작·종료 사이를 조회한다. Job/Step 이름이 일치하는 예외 블록을 우선하고, 일치하지 않으면 시간대 후보임을 명시한다. 최초 예외는 수집 범위 안의 후보이며 실제 최초 원인이나 실행 연관을 보장하지 않는다. 컨테이너 교체·로그 보존 만료·수집 한도·종료 시각 누락으로 찾지 못하면 확인 필요로 표시한다. 원본 오류 메시지는 서버에서 확인한다.

진단 발송 기록은 `diagnostics/YYYY-MM-DD.json`으로 분리한다. 요약이 이미 발송돼도 아직 보내지 않은 진단은 발송할 수 있고, 진단의 접수 불명 상태도 자동 재발송하지 않는다. 복구되지 않은 최신 실패는 다음 날에도 포함한다. JSON 첨부는 표준 MIME 메일로 전송하며 MIME 크기가 8MB를 넘으면 발송 전 실패로 처리한다. 미리보기에서도 진단 첨부를 확인할 수 있으며 실제 발송은 하지 않는다.

요약 접수 뒤 진단 발송이 실패하면 stdout에 `운영 요약: sent`가 있어도 명령은 실패로 종료한다. SES가 명시적으로 거절한 경우 허용 목록의 오류 코드만 stderr와 해당 메일의 상태 파일 `errorCode`에 남기고, 계정·주소·정책 원문은 남기지 않는다. `AccessDeniedException`과 `ses:SendRawEmail 권한 확인 필요`가 표시되면 EC2 역할의 Raw 발송 권한을 확인한다. 기존 버전의 일반 오류 문구만으로는 실패 원인을 확정할 수 없다. IAM 수정 후에도 기존 접수 불명 기록은 보존하고, 실제 SES 접수 여부를 확인한 뒤 같은 수동 요청의 상태 디렉터리와 `--retry-uncertain`을 사용해 복구한다. 이미 접수된 요약 메일은 다시 보내지 않는다.

SES 요청은 상태 디렉터리 안의 권한 `0600`인 임시 JSON 파일로 AWS CLI에 전달하고 호출 종료 후 삭제한다. CLI 입력에는 `/dev/stdin`을 사용하지 않는다. 실제 AWS CLI의 `--generate-cli-skeleton output`으로 원격 발송 없이 JSON 해석 경로를 검증한다.

### 백엔드 오류 진단 메일

같은 점검 실행에서 보고 구간 `[전날 09:00, 당일 09:00)` 한국시간의 Backend Docker stdout/stderr를 조회한다. 현재 Spring Boot 콘솔 형식의 로그 헤더에서 ERROR/FATAL 레벨을 집계하며, INFO/WARN 메시지 본문에 있는 `ERROR` 문자열은 오류로 세지 않는다. 오류가 한 건 이상이면 요약 제목을 `확인 필요`로 표시하고 같은 수신자에게 `[메추리 백엔드 오류 진단]` 별도 메일을 발송한다. 스택이 없는 ERROR도 대상이며 WARN·모든 HTTP 5xx 응답을 별도로 수집하는 기능은 아니다. 즉시 알림이 아니라 기존 매일 09:00 예약과 관리 웹의 수동 점검·발송 경로를 사용한다.

첨부 `backend-errors.json`에는 보고 구간, 수집 범위 내 오류 건수, 최대 20건의 발생 시각·레벨·예외 타입·Java 스택 위치를 담는다. 각 표본은 후속 로그 최대 200행에서 추출한다. 자유 형식 메시지·요청 ID·URL·SQL 값·인증 정보는 보내지 않는다. 원문은 서버에서 확인한다. 로그 수집은 마지막 10,000행으로 제한하며, 한도 초과 시 건수는 하한임을 표시한다. 조회 실패·시각 해석 실패는 정상으로 판정하지 않고 요약에 확인 필요로 기록한다. 오류를 확인하지 못한 조회 실패만으로 오류 진단 메일을 보내지는 않는다.

현재 컨테이너에서 보존된 로그만 조회하므로 컨테이너 교체·로그 회전으로 소실된 기록은 복구하지 못한다. 빈 조회 결과는 수집 범위에서 오류가 없다는 뜻이며 전체 구간 로그 보존을 보장하지 않는다. 콘솔 형식을 JSON 등으로 바꿀 때는 수집 파서도 함께 변경해야 한다.

발송 기록은 `backend-diagnostics/YYYY-MM-DD.json`으로 요약·배치 진단과 분리한다. 같은 날 재실행해도 이미 접수한 백엔드 메일은 다시 보내지 않는다. 같은 날 최초 발송 뒤 추가된 과거 로그를 다시 보내는 기능은 없다. 배치 진단 발송이 실패해도 백엔드 진단 발송은 시도하며, 어느 진단이든 실패하면 명령은 실패로 종료한다. 접수 불명 재시도·8MB 크기 제한·SES Raw 발송 권한은 배치 진단과 동일하다. 기존 `ses:SendRawEmail` 권한이 있으면 추가 IAM 권한은 필요하지 않다. 코드 배포 후 실제 로그 수집과 SES 접수·수신은 운영에서 별도로 확인한다.

실행 잠금과 일별 기록으로 동시 발송·재실행 중복을 막는다. 발송 요청 전 `sending`, 접수 후 `sent`를 기록한다. 응답 유실이나 발송 도중 프로세스 종료 시 `sending`/`uncertain` 기록을 남기고 자동 재발송을 중지한다. SES 접수·수신 여부를 먼저 확인한 다음, 중복 위험을 검토한 운영자만 해당 환경을 로드해 `--send --retry-uncertain`으로 수동 재시도한다. 기록 파일 삭제로 재발송을 유도하지 않는다. 발송 전 일시적 수집/실행 실패의 service 재시작은 5분 간격, 시간당 최대 3회로 제한한다.

예약 중지는 `production` 변수 `OPS_REPORT_ENABLED=false`로 변경 후 재배포하거나 서버에서 다음 명령을 사용한다. 환경 파일과 발송 이력은 보존한다.

```bash
sudo python3 /opt/recommend-food/app/install-operations-report.py disable
```

EC2 자체가 중지되거나 SES 발송 권한·서비스가 고장 나면 이 메일도 도착하지 않는다. timer/service 상태와 최초 수신 확인을 운영 활성화의 완료 기준으로 사용한다.

## 검증

```bash
python3 -m unittest scripts.tests.test_daily_operations_report
RUN_OPERATIONS_REPORT_MYSQL_TESTS=1 python3 -m unittest scripts.tests.test_operations_report_mysql
```

두 번째 검증은 Docker, `testcontainers[mysql]`, PyMySQL이 있는 환경에서 임시 MySQL 8.4 컨테이너에 실제 V1·V5 마이그레이션을 적용한다. 운영 DB에 연결하지 않는다. 시간 경계, 스냅샷 종료, Step 집계 중복, 과거 성공·장기 실행, 영상 갱신 구간, 실패 Job/Step 오류 조회를 검증한다. 단위 테스트는 일정·실패 판정, 조회 부분 실패, 진단의 값 제거·로그 시간대·MIME 첨부·별도 발송 기록, SES 요청·응답 유실·중복 방지, 설치 파일 보존과 실제 배포 전송 구문을 검증한다. 실제 SES 접수와 운영 systemd 실행은 별도 활성화 확인이 필요하다.
