# EC2 애플리케이션 Secret의 Secrets Manager·KMS 전환

Backend와 Batch 운영 설정은 각각 `recommend-food/prod/backend`, `recommend-food/prod/batch`의
SecretString JSON 객체로 관리한다. Secrets Manager는 고객 관리형 대칭 KMS 키로 암호화하며,
조회 시 EC2 인스턴스 프로파일 역할을 대신해 복호화한다. 별도 AWS access key나 직접 KMS
복호화 호출은 필요하지 않다. [AWS 암호화 흐름](https://docs.aws.amazon.com/secretsmanager/latest/userguide/security-encryption.html)

## 1. 인프라 준비

`RecommendFoodAdmin`의 기존 이미지 관리 권한은 이 스택을 허용하지 않는다.
별도 정책 원본 `deploy/application-secrets-management-policy.json`의 `<AWS_ACCOUNT_ID>`를
대상 계정으로 치환하고, IAM 관리자가 `RecommendFoodApplicationSecretsManagement` 정책을
생성해 해당 사용자에게 추가 연결한다. 기존 이미지 관리 정책은 변경하지 않는다.
정책 연결은 별도 권한 변경이며 실제 연결 결과를 확인하기 전까지 완료로 간주하지 않는다.

2026-11-24 사용자 승인 후 `RecommendFoodApplicationSecretsManagement` 고객 관리형 정책을
생성해 `RecommendFoodAdmin`에 연결했다. 실제 정책 기본 버전 `v1`의 본문과 저장소 원본의
일치를 재조회로 확인했고, 기존 `RecommendFoodInfrastructureManagement` 연결도 보존했다.
AWS Access Analyzer 오류·경고는 없었으며 custom policy 시뮬레이션에서 대상 스택의
변경 세트 생성·실행은 허용, 다른 스택과 자기 IAM 정책 변경은 거부를 확인했다.
관리 정책 연결 단계에서는 스택을 적용하지 않았으며, 같은 날 후속 사용자 승인으로
`RecommendFoodAdmin` 세션에서 `recommend-food-prod-application-secrets` 스택을 생성했다.
변경 세트 `add-ec2-secret-read-20261124`는 KMS 키·빈 Secret 두 개·EC2 inline 정책의
추가만 포함했고, 실행 후 스택 `CREATE_COMPLETE`를 확인했다. 두 Secret의 KMS 연결과
버전이 없는 빈 상태, EC2 역할의 실제 inline 정책이 승인한 두 Secret ARN·단일 KMS 키·
Secrets Manager 경유 및 암호화 컨텍스트 조건과 일치함을 재조회로 검증했다.
스택 생성 단계에서는 비밀값 조회·이관, GitHub 변수 등록과 앱 배포를 수행하지 않았다.
이후 아래 기록대로 swap과 부팅 시 자동 활성화를 해제하고, 두 Secret의 값 이관과 실제
EC2 역할을 통한 조회·복호화 및 일치 검증을 완료했다. GitHub 변수 등록과 새 배포 흐름의
EC2 사전 검증도 완료했으며 앱 배포는 남아 있다.

이 정책은 운영 스택 한 개, 운영 Secret 두 이름, `recommend-food-ec2-role`로 범위를 제한한다.
KMS 생성은 리전·요청 태그·CloudFormation 경유 조건을 적용하고, 생성 후 키 관리는
Application=recommend-food, Environment=prod, Purpose=application-secrets 태그로 제한한다.
KMS 키 정책·EC2 역할 inline 정책 변경은 CloudFormation 경유만 허용한다. 해당 스택의
템플릿을 수정할 수 있는 관리자는 EC2 역할의 권한에도 영향을 줄 수 있으므로 신뢰된 배포
관리자에게만 부여한다. IAM은 inline 정책 본문의 허용 action까지 제한하지 않으므로 배포 전
변경 세트와 템플릿 검토가 필요하다. 다른 사용자·자신의 IAM 정책 수정 권한은 포함하지 않는다.

Secret 등록·버전 복구와 필요한 KMS 사용은 허용하지만 `GetSecretValue` 조회 권한은 추가하지
않는다. Secret·스택·키 삭제, 키 비활성화, `iam:PassRole` 및 직접 KMS 복호화도 포함하지 않는다.
개발 스택에는 이 운영 전용 정책을 사용하지 않는다.

관리 권한이 있는 AWS CLI 환경에서 다음 스택을 별도로 배포한다. 실제 역할 이름을 사용하며
GitHub Actions 역할 이름이나 인스턴스 프로파일 이름을 넣지 않는다.

```bash
aws cloudformation deploy --region ap-northeast-2 \
  --stack-name recommend-food-prod-application-secrets \
  --template-file deploy/application-secrets-stack.json \
  --capabilities CAPABILITY_NAMED_IAM \
  --parameter-overrides Environment=prod Ec2RoleName=<EXISTING_EC2_ROLE_NAME>
```

스택은 자동 키 회전이 활성화된 KMS 키, 값이 비어 있는 두 Secret, 기존 EC2 역할에 붙일
조회 전용 정책을 생성한다. Secret과 KMS 키는 스택 삭제·교체 시 보존한다. 보존된 리소스가
있으면 같은 이름으로 스택을 다시 생성하기 전에 import 또는 별도 복구 계획이 필요하다.
개발 환경은 `Environment=dev`의 별도 스택과 별도 EC2 역할을 사용한다.

EC2는 두 Secret ARN에 대한 `secretsmanager:GetSecretValue`와 지정 키의 `kms:Decrypt`만
추가로 받는다. KMS 권한은 Secrets Manager 경유 및 두 Secret의 암호화 컨텍스트로 제한된다.
EC2의 기존 ECR·SSM 권한은 유지한다. Secret 등록 담당자는 별도로 해당 Secret의
`secretsmanager:PutSecretValue`, 키의 `kms:GenerateDataKey`, `kms:Decrypt` 권한이 필요하다.
GitHub 배포 역할에는 비밀값 조회 권한이 필요하지 않다.

EC2에서 Secrets Manager HTTPS endpoint로 나갈 수 있어야 한다. 인터넷 경로가 없는
서브넷은 Secrets Manager interface VPC endpoint, private DNS, endpoint 정책과 보안 그룹의
443 접근을 준비한다. EC2의 Python 3, AWS CLI v2 및 Docker Compose 2.30.0 이상을 확인한다.

### EC2 실행 환경 점검 기록 (2026-11-24)

`RecommendFoodAdmin`에는 SSM 조회 권한이 없어 `DescribeInstanceInformation`이 거부됐다.
사용자가 기존 EC2 접속 계정으로 연 Session Manager 터미널에서 읽기 전용 점검을 수행했다.
IAM 권한을 추가하지 않았으며 환경 파일·비밀값은 읽지 않았다.

| 항목 | 확인 결과 |
| --- | --- |
| Python | 3.9.25 |
| AWS CLI | 2.33.15 |
| Docker Compose | 5.1.2 |
| `/dev/shm` | 쓰기 가능한 tmpfs, 약 1.9 GiB 여유 |
| 메모리 | 총 3835 MiB, 점검 순간 available 1745 MiB |
| swap | `/swapfile` 2 GiB 활성, 점검 순간 소량 사용 |
| 루트 파일시스템·EBS | XFS, 30 GiB EBS의 Encrypted=No |

위 표는 최초 점검 결과다. 당시 실행 도구와 tmpfs 점검은 완료했지만 swap 보호 요건은
미충족이었다. tmpfs 페이지가
암호화되지 않은 swap에 기록될 수 있으므로 비밀값 이관 전에 swap 비활성화 또는 암호화
조치가 필요하다. swap 비활성화 시 부하 증가에 따른 메모리 부족 가능성을 검토한다.
이 점검에서 swap·fstab·볼륨·컨테이너 설정을 변경하거나 서비스를 재시작하지 않았다.

### swap 비활성화 적용 기록 (2026-11-24)

후속 요청으로 swap을 비활성화했다. 적용 직전 가용 메모리 1735 MiB와 swap 사용량
44 KiB를 확인했고, 실행 시 가용 메모리가 swap 사용량보다 1 GiB 이상 많은지 재검사했다.
`/etc/fstab` 원본을 `/etc/fstab.before-secrets-manager.*`로 권한과 함께 백업한 뒤
`swapoff /swapfile`을 실행하고, fstab의 해당 swap 활성화 한 줄만 주석 처리했다.
`systemctl daemon-reload` 후 생성된 swap unit이 사라진 것을 확인했다.

`free`의 swap 총량 0, 빈 `swapon --show`, 활성 swap unit 없음, fstab 검증 오류·경고 없음과
백업 대비 의도한 한 줄만 변경됐음을 확인했다. 적용 후 가용 메모리는 1743 MiB였다.
`/swapfile`과 기존 환경 파일을 보존했으며, Backend·Batch·MySQL·Redis의 healthy 상태와
Nginx의 실행 상태도 유지됐다. 서비스 재시작이나 재부팅은 수행하지 않았으므로 실제 재부팅 후
검증은 남아 있다. 기반 EBS의 암호화 상태와 기존 swap 파일 내용은 변경하지 않았다.

## 2. 값 등록과 기존 파일 보존

### 이관 사전 점검과 최초 변경 세트 준비 (2026-11-24)

EC2의 `backend.env`와 `batch.env`는 일반 파일이며 모두 권한 `600`으로 존재한다.
기존 Compose 설정을 메모리에서 해석해 Backend 14개·Batch 20개 항목의 JSON 변환 가능성을
확인했다. 지원하지 않는 행, 중복 키, 누락·비문자열 값은 없었고 원문 값은 출력하지 않았다.
환경 파일은 변경하지 않았으며 점검 당시 EC2에는 새 Secret 조회 wrapper가 없었다.

EC2 역할은 조회용이므로 파일을 호스트 밖으로 꺼내지 않고 등록하기 위한 임시 권한 변경
세트 `temporary-secret-migration-20261124-054926`를 준비했다. 상태는 `CREATE_COMPLETE`·
`AVAILABLE`이었으며 `Ec2ReadPolicy` 한 개의 수정만 포함하고 리소스 교체는 없었다.
이 최초 변경 세트는 실행하지 않았으며 당시 Secret 두 개의 버전 없는 빈 상태를 재확인했다.

추가 범위는 두 Secret ARN의 `secretsmanager:PutSecretValue`와 전용 키의
`kms:GenerateDataKey`다. KMS에는 기존 Secrets Manager 경유·두 Secret 암호화 컨텍스트
조건을 유지하고, 두 권한 모두 2026-11-24 16:49:26 KST까지의 만료 조건을 뒀다.
후속 진행 요청 시 이 시각이 지나 아래처럼 새 변경 세트를 준비했다.

### 값 이관과 조회 전용 권한 복원 완료 (2026-11-24)

후속 진행 요청에 따라 동일 범위·2시간 제한의 변경 세트
`temporary-secret-migration-20261124-110305`를 준비·검토하고 실행했다.
만료 조건은 2026-11-24 22:03:05 KST였으며, `Ec2ReadPolicy` 한 개 수정·교체 없음과
스택 `UPDATE_COMPLETE`를 확인한 뒤 이관했다.

EC2 내부에서 기존 Compose가 해석한 Backend 14개·Batch 20개 설정을 각각 문자열 값의
SecretString JSON으로 등록했다. `/dev/shm` tmpfs의 디렉터리 `700`·파일 `600`을 사용하고
AWS CLI에 파일 경로만 전달했으며, 비밀값과 AWS 오류 원문은 출력하지 않았다.
실제 EC2 역할로 각 `AWSCURRENT`를 조회·복호화해 등록한 JSON 전체와 정확히 일치함을
검증했다. 두 Secret 각각 버전 한 개와 `AWSCURRENT`가 있음을 관리 세션에서도 확인했다.
원본 환경 파일의 해시 불변과 임시 tmpfs 디렉터리 정리도 확인했다.

이어 `restore-secret-read-only-20261124-110305` 변경 세트를 검토·실행해 임시 권한을
제거했다. 스택 `UPDATE_COMPLETE`, 템플릿의 변경 전 원본과 완전 일치, 실제 EC2 inline 정책의
두 Secret `GetSecretValue`·전용 키의 제한된 `Decrypt`만 존재함을 재조회로 확인했다.
`PutSecretValue`·`GenerateDataKey` 임시 구문은 제거됐다.

GitHub 변수 등록, 새 배포 스크립트 적용, 필수 설정 검증 스크립트 실행 및 앱 배포·서비스
재시작은 수행하지 않았다. 기존 환경 파일을 보존하며 후속 배포 사전 검증은 별도로 수행한다.

기존 운영 `backend.env`, `batch.env`와 로컬 `.env`는 삭제·이동·덮어쓰지 않는다.
Secret 값을 CloudFormation 템플릿·파라미터, GitHub 변수 또는 SSM 명령에 넣지 않는다.
AWS 콘솔의 Secret 값 편집 화면에서 기존 설정을 JSON 객체로 옮긴다. CLI를 이용한다면
권한이 제한된 tmpfs 파일을 준비해 `put-secret-value --secret-string file://...`로 전달하고
응답은 `--query VersionId --output text`로 제한한다. 실제 값을 명령줄에 직접 쓰지 않는다.

형식 예시(실제 값 아님):

```json
{
  "DB_USERNAME": "example-user",
  "DB_PASSWORD": "replace-with-existing-value",
  "REDIS_PASSWORD": "replace-with-existing-value",
  "APPLE_PRIVATE_KEY": "-----BEGIN PRIVATE KEY-----\nexample\n-----END PRIVATE KEY-----"
}
```

위 예시는 전체 항목이 아니다. [운영 배포 문서의 필수 항목](server-deployment-pipeline.md#6-backend와-batch-환경변수-구성)을
모두 등록한다. boolean, 숫자와 cron도 문자열로 지정하며, dotenv의 감싸는 따옴표는 JSON
값에 포함하지 않는다. 키는 대문자 환경변수 이름이며 중복 키·비문자열 값은 거부한다.
`$`, 따옴표, `#`, `=`는 그대로 전달된다. Apple PEM 실제 개행은 애플리케이션이 지원하는
리터럴 `\n`으로 변환하며, 다른 값의 개행·CR·NUL은 거부한다.

두 Secret의 Apple client ID, 암호화 키 링, `HISTORY_USAGE_CONSENT_POLICY_VERSION`을
맞춘다. 기존 Apple credential 암호화 키 링은 저장된 토큰 복호화에 필요하므로 그대로 이관한다.
이번 KMS 키는 Secret 저장 암호화용이며 애플리케이션의 토큰 암호화 알고리즘을 교체하지 않는다.
DB·Redis 서버의 기존 인증정보도 변경하지 않는다. 인프라 Compose와 TLS 인증서 파일은 별도 관리 범위다.

## 3. 배포 전 점검과 적용

### 운영 변수 등록과 EC2 사전 검증 완료 (2026-11-24)

GitHub `production` Environment에 `BACKEND_SECRET_ID`와 `BATCH_SECRET_ID`를 추가했다.
두 값이 EC2에서 실제 조회한 각 Secret ARN과 정확히 일치함을 재조회로 확인했고,
기존 변수 이름들도 보존됐음을 확인했다. 실제 ARN과 비밀값은 이 문서에 기록하지 않는다.

현재 작업 디렉터리의 `run-with-secrets.py`, `validate-env.sh`, `compose.yml`을 EC2의
보호된 tmpfs 디렉터리에 임시 준비해 새 조회 wrapper를 실행했다. 조회 전용 EC2 역할로
두 Secret을 읽고 필수 설정 검증 및 새 Compose의 `config --quiet`를 모두 종료 코드 0으로
통과했다. Compose의 project directory와 `.deploy.env`는 기존 배포 경로를 사용했다.

검증용 코드·설정과 wrapper의 임시 환경 파일은 종료 후 정리했다. 기존 운영 환경 파일·
Compose·검증 스크립트의 해시 불변, 컨테이너 ID 유지 및 Backend·Batch·MySQL·Redis의
healthy 상태를 확인했다. 운영 배포 경로에 새 스크립트를 설치하거나 컨테이너를 교체하지
않았다. 운영 반영은 `develop → main` PR과 필수 CI 검증을 거쳐 진행하며,
이 사전 검증은 실제 앱 배포 완료를 의미하지 않는다.

스택 출력의 `BackendSecretArn`, `BatchSecretArn`을 GitHub `production` Environment의
`BACKEND_SECRET_ID`, `BATCH_SECRET_ID` 변수에 등록한다. ARN은 비밀값이 아니다.
EC2 Session Manager에서 같은 ARN과 리전을 환경변수로 지정한 뒤 새 공개 스크립트로 점검한다.

```bash
export AWS_REGION=ap-northeast-2
export BACKEND_SECRET_ID=<BackendSecretArn>
export BATCH_SECRET_ID=<BatchSecretArn>
cd /opt/recommend-food/app
python3 run-with-secrets.py sh -c './validate-env.sh "$BACKEND_ENV_FILE" "$BATCH_ENV_FILE"'
```

IAM·KMS 접근, 네트워크, JSON 또는 모듈 설정 불일치가 있으면 배포를 중단하고 기존 컨테이너를
유지한다. 점검 성공 후 저장소 배포 절차에 따라 적용하고 health check 및 Apple·Google 로그인,
YouTube 배치 연동을 확인한다. AWS 스택 생성과 실제 Secret 등록은 코드 변경만으로 적용되지 않는다.

## 4. 실행·회전·복구 동작

SSM 호출부가 `run-with-secrets.py`를 실행해 각 Secret의 `AWSCURRENT`를 한 번씩 조회한 뒤
`deploy.sh`를 한 번 호출한다. `deploy.sh`는 Secret 조회나 자기 자신 재호출을 하지 않는다.
호출마다 `/dev/shm` tmpfs에 디렉터리 700, 파일 600으로 임시 설정을 만든다. 디스크로 대체하지
않으며 검증과 컨테이너 교체·자동 rollback이 끝나면 삭제한다. SIGTERM/SIGINT는 자식에게
전달하고 종료 후 정리한다. SIGKILL·호스트 장애 시 정리되지 않은 tmpfs 파일은 재부팅까지
남을 수 있으므로 실행 중 작업을 확인한 뒤 해당 임시 디렉터리만 별도로 정리한다. 호스트의
swap을 사용한다면 비활성화하거나 암호화해 tmpfs 페이지가 평문 디스크로 내려가지 않게 한다.

Compose raw env 형식을 사용하므로 2.30.0 이상이 필요하다.
[Docker env_file 문서](https://docs.docker.com/reference/compose-file/services/#env_file)
실행 중인 컨테이너 환경에는 평문 값이 존재하므로 Docker·root 접근 권한을 제한하고
`docker inspect`, `docker compose config`, shell `set -x`로 설정 전체를 출력하지 않는다.
`.deploy.env`와 `.deploy.previous.env`에는 이미지 태그와 registry만 저장한다.
TLS 갱신과 약관 정적 사이트 배포는 `/dev/null` 환경 파일로 Nginx만 조작하며
Secrets Manager 조회에 의존하지 않는다.

Secret 값을 변경해도 실행 중인 컨테이너는 자동 갱신되지 않는다. 두 Secret 변경을 완료한 뒤
같은 이미지로 재배포해 반영한다. KMS 자동 키 회전은 API 키·DB 비밀번호·Apple 키를 자동으로
교체하지 않는다. 두 Secret 조회는 원자적이지 않으므로 공유 설정 변경 중에는 배포를 멈춘다.

자동 이미지 rollback은 이번 배포에서 조회한 설정을 계속 사용한다. Secret 버전은 자동으로
되돌리지 않는다. 잘못된 Secret 변경은 버전 기록에서 승인된 이전 값을 복구한 후 재배포한다.
이미지 rollback 시에도 새 Secret·DB 스키마와 이전 이미지의 호환성을 확인한다.
기존 EC2 env 파일로의 자동 fallback은 없다.

수동 배포와 컨테이너 생성·재생성에는 위 환경변수 세 개를 설정하고 wrapper를 사용한다.

```bash
python3 run-with-secrets.py ./deploy.sh <ECR_REGISTRY> <IMAGE_TAG>
python3 run-with-secrets.py docker compose --env-file .deploy.env up -d --wait
```

상태·로그 조회는 Secret 조회 없이 실행한다. `/dev/null`은 아래 조회 명령에만 사용하며,
Backend·Batch 컨테이너 생성·재생성에는 사용하지 않는다.

```bash
BACKEND_ENV_FILE=/dev/null BATCH_ENV_FILE=/dev/null docker compose --env-file .deploy.env ps
BACKEND_ENV_FILE=/dev/null BATCH_ENV_FILE=/dev/null docker compose --env-file .deploy.env logs --tail=100 backend
```

실제 환경 검증에서는 조회 실패 시 컨테이너가 교체되지 않는지, 정상 종료·실패·SIGTERM 후
임시 파일이 제거되는지, 재부팅 후 기존 컨테이너가 `unless-stopped` 정책으로 재시작하는지
확인한다. 컨테이너 재생성에는 Secret 재조회가 필요하다. 기존 EC2 파일의 최종 폐기는 전환
검증 후 별도로 승인받아 수행한다.
