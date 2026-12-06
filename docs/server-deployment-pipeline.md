# EC2 서버 배포 파이프라인 구축 절차

이 문서는 GitHub Actions, Amazon ECR, AWS Systems Manager와 Docker Compose를
사용해 Backend와 Batch를 단일 EC2에 배포하는 전체 절차를 순서대로 설명한다.
Flutter 앱 배포는 범위에 포함하지 않는다.

개인정보 접속·감사 로그를 위한 새 배포는 [접근 감사 운영 절차](privacy/access-audit-operation.md)를
먼저 따른다. 새 Compose 적용 전에 서울 CloudWatch 로그 그룹과 EC2 writer 권한을 준비해야 한다.
감사 도구·unit 동기화는 계정 발급이나 기존 DB 직접 조회 권한 회수를 대신하지 않는다.

## 0. 최종 구성

```text
GitHub main push
  -> common-module, Backend, Batch 검증
  -> Backend와 Batch Docker 이미지 빌드
  -> Amazon ECR에 commit SHA 태그로 push
  -> Systems Manager로 EC2의 run-with-secrets.py 실행
  -> EC2 IAM 역할로 KMS 암호화된 Secrets Manager 설정 조회
  -> deploy.sh로 컨테이너 배포
  -> Backend가 Flyway 실행 후 Hibernate 스키마 검증
  -> Backend, Batch, Nginx health check
  -> 실패하면 직전 이미지 태그로 rollback
```

Docker 이미지 빌드 Job은 `DOCKER_BUILD_RECORD_UPLOAD=false`로 빌드 기록의
GitHub Artifacts 자동 업로드를 비활성화한다. 이미지의 ECR push와 빌드 캐시,
음식 이미지 게시 산출물 보관은 유지한다. 이미 업로드된 빌드 기록은 자동 삭제되지 않는다.

EC2 안에서는 다음 두 Compose 프로젝트를 독립적으로 운영한다.

- `/opt/recommend-food/infra`: 기존 MySQL과 Redis
- `/opt/recommend-food/app`: Backend, Batch와 Nginx

두 Compose 프로젝트는 외부 Docker 네트워크 `recommend-food-private`를
공유한다. Backend와 Batch는 이 네트워크에서 `mysql`, `redis` 서비스 이름으로
데이터 저장소에 직접 접근한다. 호스트의 MySQL `3306`과 Redis `6379`는 운영
점검을 위해 loopback에만 바인딩하며, 외부 요청은 Nginx의 `80` 포트만 받는다.

## 1. 저장소 변경 검토 및 main 반영

GitHub Free 비공개 저장소에서는 PR 서버 검증과 안전 병합 스크립트를 사용한다.

- [GitHub Free 안전 병합 절차](github-free-merge-workflow.md)

다음 파일이 배포 구성에 포함되어야 한다.

```text
.github/workflows/server-deploy.yml
Dockerfile.backend
Dockerfile.batch
.dockerignore
deploy/compose.yml
deploy/deploy.sh
deploy/run-with-secrets.py
deploy/application-secrets-stack.json
deploy/tls.sh
deploy/nginx/conf.d/default.conf
deploy/backend.env.example
deploy/batch.env.example
backend/src/main/resources/db/migration/
```

로컬에서 서버 모듈을 검증한다.

```bash
./scripts/verify-server.sh
```

스크립트는 Common module, Backend, Batch 순서로 테스트와 Javadoc 검증을
실행하며 하나라도 실패하면 즉시 종료한다.

이 단계에서는 아직 `main`에 push하지 않는다. 워크플로가 활성화되기 전에 AWS와
EC2 설정을 먼저 완료해야 첫 배포 실패를 피할 수 있다.

## 2. ECR 저장소 생성

AWS CLI가 로그인된 로컬 PC 또는 AWS CloudShell에서 실행한다. EC2 Session
Manager 내부에서 실행하지 않는다. CLI 설치와 인증이 준비되지 않았다면
[AWS CLI와 CloudShell 사용](aws-cli-setup.md)을 먼저 따른다.

리전을 지정한다.

```bash
export AWS_REGION=ap-northeast-2
```

서울 리전 코드는 `ap-northeast-2`이며 GitHub Actions 워크플로에도 같은 값이
고정되어 있다.

Backend와 Batch 저장소를 생성한다.

```bash
aws ecr create-repository \
  --region "$AWS_REGION" \
  --repository-name recommend-food-backend \
  --image-scanning-configuration scanOnPush=true \
  --image-tag-mutability IMMUTABLE

aws ecr create-repository \
  --region "$AWS_REGION" \
  --repository-name recommend-food-batch \
  --image-scanning-configuration scanOnPush=true \
  --image-tag-mutability IMMUTABLE
```

완료 조건:

- `recommend-food-backend`, `recommend-food-batch` 저장소 존재
- 두 저장소 모두 immutable tag와 push scan 사용

동일 commit의 실패한 워크플로를 재실행하면 immutable tag가 이미 존재할 수 있다.
`build-images` Job은 `ecr:BatchGetImage`로 Backend와 Batch 태그를 각각 확인하고,
이미 존재하는 이미지는 다시 push하지 않고 재사용한다. 이미지 조회 자체가 실패하거나
예상하지 못한 개수의 이미지가 반환되면 빌드를 진행하지 않고 실패한다.

이미지 준비와 EC2 배포는 `build-images`, `deploy` Job으로 분리한다. 최초 실행에서
이미지 push 후 EC2 배포만 실패한 경우 GitHub Actions의 `Re-run failed jobs`는 성공한
이미지 Job을 반복하지 않고 `deploy` Job부터 다시 실행한다. 전체 Job을 재실행하더라도
기존 SHA 태그 확인으로 immutable tag 충돌을 방지한다.

## 3. GitHub Actions용 AWS OIDC 구성

### 3.1 GitHub OIDC provider 생성

IAM의 `Identity providers`에 다음 OpenID Connect provider를 한 번만 등록한다.

```text
Provider URL: https://token.actions.githubusercontent.com
Audience: sts.amazonaws.com
```

### 3.2 배포 역할 생성

예시 역할명은 `RecommendFoodGitHubDeployRole`이다. 신뢰 정책에서
`OWNER/REPOSITORY`를 실제 GitHub 저장소로 교체한다. GitHub Environment 이름은
워크플로와 동일한 `production`을 사용한다.

```json
{
  "Version": "2012-10-17",
  "Statement": [
    {
      "Effect": "Allow",
      "Principal": {
        "Federated": "arn:aws:iam::<AWS_ACCOUNT_ID>:oidc-provider/token.actions.githubusercontent.com"
      },
      "Action": "sts:AssumeRoleWithWebIdentity",
      "Condition": {
        "StringEquals": {
          "token.actions.githubusercontent.com:aud": "sts.amazonaws.com",
          "token.actions.githubusercontent.com:sub": "repo:OWNER/REPOSITORY:environment:production"
        }
      }
    }
  ]
}
```

역할 권한에는 두 ECR 저장소 push와 대상 EC2에 대한 SSM 명령 실행을 허용한다.
추가로 이미지 스택의 `UploadPolicyArn`과 `InvalidationPolicyArn` 정책을 GitHub 배포 역할에 연결한다. 이미지 게시에는 버킷 읽기·쓰기·이전 버전 확인, 버전 관리 조회와 대상 CloudFront 배포의 조회·무효화 권한이 필요하다. EC2 역할에는 이미지 업로드 권한을 추가하지 않는다.
아래 ARN의 계정, 리전과 인스턴스 ID를 실제 값으로 교체한다.
생성한 정책의 이름, 연결 대상과 운영 상태는
[AWS IAM 정책 목록](aws-iam-policies.md)에서 관리한다.

```json
{
  "Version": "2012-10-17",
  "Statement": [
    {
      "Effect": "Allow",
      "Action": "ecr:GetAuthorizationToken",
      "Resource": "*"
    },
    {
      "Effect": "Allow",
      "Action": [
        "ecr:BatchCheckLayerAvailability",
        "ecr:BatchGetImage",
        "ecr:CompleteLayerUpload",
        "ecr:GetDownloadUrlForLayer",
        "ecr:InitiateLayerUpload",
        "ecr:PutImage",
        "ecr:UploadLayerPart"
      ],
      "Resource": [
        "arn:aws:ecr:<REGION>:<AWS_ACCOUNT_ID>:repository/recommend-food-backend",
        "arn:aws:ecr:<REGION>:<AWS_ACCOUNT_ID>:repository/recommend-food-batch"
      ]
    },
    {
      "Effect": "Allow",
      "Action": "ssm:SendCommand",
      "Resource": [
        "arn:aws:ssm:<REGION>::document/AWS-RunShellScript",
        "arn:aws:ec2:<REGION>:<AWS_ACCOUNT_ID>:instance/<EC2_INSTANCE_ID>"
      ]
    },
    {
      "Effect": "Allow",
      "Action": "ssm:GetCommandInvocation",
      "Resource": "*"
    }
  ]
}
```

완료 조건:

- GitHub용 장기 access key를 발급하지 않음
- 역할 ARN 확보
- 신뢰 정책이 저장소와 `production` Environment로 제한됨

## 4. EC2 역할에 ECR pull 권한 추가

현재 EC2 역할에는 `AmazonSSMManagedInstanceCore`가 연결되어 있어야 한다. 같은
역할에 다음 ECR pull 권한을 추가한다.

```json
{
  "Version": "2012-10-17",
  "Statement": [
    {
      "Effect": "Allow",
      "Action": "ecr:GetAuthorizationToken",
      "Resource": "*"
    },
    {
      "Effect": "Allow",
      "Action": [
        "ecr:BatchCheckLayerAvailability",
        "ecr:GetDownloadUrlForLayer",
        "ecr:BatchGetImage"
      ],
      "Resource": [
        "arn:aws:ecr:<REGION>:<AWS_ACCOUNT_ID>:repository/recommend-food-backend",
        "arn:aws:ecr:<REGION>:<AWS_ACCOUNT_ID>:repository/recommend-food-batch"
      ]
    }
  ]
}
```

EC2에서 AWS CLI를 확인한다.

```bash
aws --version
aws sts get-caller-identity
```

AWS CLI가 없으면 Amazon Linux 패키지로 설치한다.

```bash
sudo dnf install -y awscli-2
```

## 5. EC2 애플리케이션 디렉터리 준비

Session Manager로 EC2에 접속한다.

```bash
sudo mkdir -p /opt/recommend-food/app/nginx/conf.d
sudo mkdir -p /opt/recommend-food/app/nginx/certs
sudo chown -R "$(id -u):$(id -g)" /opt/recommend-food/app
chmod 700 /opt/recommend-food/app
```

GitHub Actions는 배포할 때 다음 공개 파일을 Base64로 인코딩해 SSM으로 전달한다.

```text
deploy/compose.yml                 -> /opt/recommend-food/app/compose.yml
deploy/deploy.sh                   -> /opt/recommend-food/app/deploy.sh
deploy/run-with-secrets.py         -> /opt/recommend-food/app/run-with-secrets.py
deploy/validate-env.sh             -> /opt/recommend-food/app/validate-env.sh
deploy/tls.sh                      -> /opt/recommend-food/app/tls.sh
deploy/nginx/conf.d/default.conf   -> /opt/recommend-food/app/nginx/conf.d/default.conf
deploy/daily-operations-report.py  -> /opt/recommend-food/app/daily-operations-report.py
deploy/install-operations-report.py -> /opt/recommend-food/app/install-operations-report.py
```

EC2에서는 임시 파일로 복원한 뒤 운영 경로에 설치하므로 수동 전달과 private
GitHub credential이 필요하지 않다. 워크플로는 `compose.yml`과 Nginx 설정에
`600`, `deploy.sh`, `run-with-secrets.py`, `validate-env.sh`, `tls.sh`에 `700` 권한을 적용한다.
운영 요약의 Python 스크립트 두 개도 `700` 권한으로 설치한다.

애플리케이션 환경변수는 Secrets Manager에서 가져온다. EC2에 `backend.env`,
`batch.env`를 생성하지 않는다. 기존 파일은 자동 삭제·변경하지 않으며 새 배포에서 읽지 않는다.
EC2에 Python 3, AWS CLI v2, Docker Compose **2.30.0 이상**과 `/dev/shm` tmpfs가 필요하다.

```bash
python3 --version
docker compose version
findmnt -T /dev/shm -n -o FSTYPE
```

조회·검증 실패 시 컨테이너 교체를 시작하지 않는다. 비밀값은 SSM 명령과 GitHub Actions
로그에 전송하지 않는다. GitHub 배포 역할에는 Secrets Manager 조회 권한을 부여하지 않는다.

## 6. Backend와 Batch 환경변수 구성

먼저 [Secrets Manager·KMS 전환 절차](application-secrets-manager.md)를 따라 별도
CloudFormation 스택, EC2 조회 권한과 두 Secret 값을 준비한다. 아래 env 형식은 항목 목록이며,
Secrets Manager에는 **모든 값을 문자열로 지정한 JSON 객체**로 등록한다.
`deploy/backend.env.example`, `deploy/batch.env.example`은 항목 참고용이며 로컬 개발은 기존 `.env`를 유지한다.

```bash
export AWS_REGION=ap-northeast-2
export BACKEND_SECRET_ID=<BackendSecretArn>
export BATCH_SECRET_ID=<BatchSecretArn>
```

`backend.env` 필수 항목:

Google OAuth 운영 환경을 구성하거나 교체할 때 `GOOGLE_SERVER_CLIENT_ID`는 Flutter
운영 `.env.prod`의 동일 항목과 일치시킨다. 운영 Google Cloud 프로젝트의 **웹 애플리케이션**
OAuth 클라이언트 ID를 사용하며 iOS 클라이언트 ID나 클라이언트 보안 비밀번호를 넣지 않는다.
로컬 `backend/.env`는 개발용이므로 운영 ID로 덮어쓰지 않는다. Backend Secret의
해당 항목을 수정하고 재배포해야 반영된다.
Flutter 로컬 파일 변경만으로 EC2 환경변수나 실행 중인 서버가 갱신되지는 않는다.

```dotenv
DB_USERNAME=recommend_food
DB_PASSWORD=<MYSQL_APP_PASSWORD>
REDIS_PORT=6379
REDIS_PASSWORD=<REDIS_PASSWORD>
JWT_SECRET=<RANDOM_SECRET>
GOOGLE_SERVER_CLIENT_ID=<GOOGLE_CLIENT_ID>
APPLE_CLIENT_ID=<IOS_BUNDLE_ID>
APPLE_TEAM_ID=<APPLE_DEVELOPER_TEAM_ID>
APPLE_KEY_ID=<APPLE_SIGN_IN_KEY_ID>
APPLE_PRIVATE_KEY=<APPLE_SIGN_IN_PRIVATE_KEY_PEM>
APPLE_CREDENTIAL_ENCRYPTION_ACTIVE_KEY_VERSION=v1
APPLE_CREDENTIAL_ENCRYPTION_KEYS=v1=<BASE64_ENCODED_32_BYTE_KEY>
HISTORY_USAGE_CONSENT_POLICY_VERSION=2026-09-01
FOOD_IMAGES_BASE_URL=<ENVIRONMENT_HTTPS_IMAGE_ORIGIN>
```

`batch.env` 필수 항목:

```dotenv
DB_USERNAME=recommend_food
DB_PASSWORD=<MYSQL_APP_PASSWORD>
REDIS_PORT=6379
REDIS_PASSWORD=<REDIS_PASSWORD>
YOUTUBE_API_KEY=<YOUTUBE_API_KEY>
APPLE_CLIENT_ID=<IOS_BUNDLE_ID>
APPLE_TEAM_ID=<APPLE_DEVELOPER_TEAM_ID>
APPLE_KEY_ID=<APPLE_SIGN_IN_KEY_ID>
APPLE_PRIVATE_KEY=<APPLE_SIGN_IN_PRIVATE_KEY_PEM>
APPLE_CREDENTIAL_ENCRYPTION_KEYS=v1=<BASE64_ENCODED_32_BYTE_KEY>
APPLE_CREDENTIAL_REENCRYPTION_ENABLED=false
APPLE_CREDENTIAL_REENCRYPTION_CRON=0 */5 * * * *
APPLE_CREDENTIAL_REENCRYPTION_BATCH_SIZE=100
APPLE_TOKEN_REVOCATION_ENABLED=true
APPLE_TOKEN_REVOCATION_CRON=0 * * * * *
APPLE_TOKEN_REVOCATION_BATCH_SIZE=20
APPLE_TOKEN_REVOCATION_MAX_ATTEMPTS=10
APPLE_TOKEN_REVOCATION_INITIAL_BACKOFF=1m
APPLE_TOKEN_REVOCATION_MAX_BACKOFF=6h
HISTORY_USAGE_CONSENT_POLICY_VERSION=2026-09-01
MUKBANG_COLLECTION_ENABLED=true
MUKBANG_SEARCH_RESULT_RETENTION_ENABLED=true
```

Backend와 Batch의 `HISTORY_USAGE_CONSENT_POLICY_VERSION`은 반드시 같은 값으로
설정한다. `APPLE_CREDENTIAL_ENCRYPTION_KEYS`도 두 모듈에 같은 키 링을 배포하며, Batch가
미처리 철회 작업의 모든 키 버전을 복호화할 수 있을 때만 이전 키를 제거한다. 값이 없는 상태로
`docker compose config`를 실행하면 secret이 출력될
수 있으므로 운영 화면과 로그에 전체 구성을 출력하지 않는다.

배포 시작 시 `validate-env.sh`가 tmpfs의 두 파일에서 DB·Redis, Backend JWT·Google,
Batch YouTube와 Apple 필수 설정 존재 여부 및 중복 항목을 확인한다.
또한 두 모듈의 Apple client ID, credential 암호화 키 링과 개인정보 동의 정책 버전이 같은지,
Backend의 활성 암호화 키 버전이 키 링에 포함되어 있는지 검증한다. 오류에는 설정 이름만
표시하고 실제 값은 출력하지 않는다. 수동으로 사전 점검할 때도 같은 검증기를 사용한다.

음식 이미지 설정도 컨테이너 교체 전에 검증한다. Backend의 `FOOD_IMAGES_BASE_URL`은
인증정보·경로·쿼리·fragment 없는 HTTPS DNS origin이어야 한다. 누락·빈 값·중복·잘못된 값은 배포를 중단한다.
새 Batch는 DB 음식의 영상만 수집하므로 이미지 저장소 설정이나 S3 권한이 필요하지 않다.
기존 batch.env와 템플릿에 남아 있는 FOOD_IMAGE_STORAGE_TYPE, FOOD_IMAGES_S3_BUCKET,
이미지 검사 목적의 AWS_REGION은 사용하지 않는다. 기존 환경 파일과 IAM 연결은 자동 변경하지 않는다.
신규 음식 등록 마이그레이션을 배포하기 전에 WebP 게시·제공 검증을 완료하고 기존 수집 배치를 중지한다.
시드 미등록 음식 확인과 전환 순서는 [음식 관리 및 수집 흐름](food-category-seed-processing-flow.md)을 따른다.
검증기는 네트워크 요청이나 `.env` 수정을 하지 않으므로 실제 리소스 대응·IAM 접근 확인은
[이미지 배포·교체 확인](food-image-publication.md#배포교체-확인)의 별도 항목을 수행한다.

```bash
cd /opt/recommend-food/app
python3 run-with-secrets.py sh -c './validate-env.sh "$BACKEND_ENV_FILE" "$BATCH_ENV_FILE"'
```

## 7. 기존 MySQL 백업 및 Flyway 기준선 준비

첫 운영 배포 전에 반드시 MySQL 백업을 생성한다. 기존 인프라 Compose 경로에서
실행한다.

```bash
cd /opt/recommend-food/infra
BACKUP_FILE="/opt/recommend-food/backups/mysql/pre-flyway-$(date +%Y%m%d-%H%M%S).sql"
sudo docker compose exec -T mysql sh -c \
  'exec mysqldump -u root -p"$MYSQL_ROOT_PASSWORD" \
  --single-transaction --routines --triggers "$MYSQL_DATABASE"' \
  > "$BACKUP_FILE"
chmod 600 "$BACKUP_FILE"
test -s "$BACKUP_FILE"
```

빈 운영 DB에서는 Backend의 첫 prod 기동 시
`backend/src/main/resources/db/migration/V1__initial_schema.sql`이 Backend·Batch
JPA 테이블과 Spring Batch 메타데이터 테이블을 생성한다. 기존 스키마가 있는 DB는
`baseline-on-migrate` 설정으로 현재 스키마를 버전 `1`에 등록하고 V1 실행을
건너뛴다. 이후 migration은 반드시
`backend/src/main/resources/db/migration/V2__*.sql`부터 추가한다.

주의 사항:

- V1은 빈 DB의 초기 스키마만 생성하며 기존 스키마를 보정하지 않음
- 기존 스키마를 baseline할 때는 먼저 Hibernate `validate`를 통과하는 상태인지 확인
- 이미 적용한 migration 파일을 수정하거나 삭제하지 않음
- 운영 DB의 down migration을 자동 실행하지 않음

첫 배포 후 다음 SQL로 기준선 등록을 확인한다.

```sql
SELECT installed_rank, version, description, type, success
FROM flyway_schema_history
ORDER BY installed_rank;
```

## 8. Nginx와 네트워크 준비

MySQL·Redis Infra Compose를 구성하기 전에 생성한 공유 네트워크가 존재하는지
확인한다. 아직 없다면 생성하고 Infra Compose를 다시 적용한다.

```bash
sudo docker network inspect recommend-food-private >/dev/null 2>&1 || \
  sudo docker network create recommend-food-private
cd /opt/recommend-food/infra
sudo docker compose up -d
```

EC2 보안 그룹에서 애플리케이션 운영에 필요한 인바운드만 허용한다.

```text
HTTP   TCP 80   0.0.0.0/0
HTTPS  TCP 443  0.0.0.0/0
```

MySQL `3306`, Redis `6379`, Batch actuator `8081`은 외부에 열지 않는다. 현재
Nginx는 `api.meochuri.xyz`의 HTTP 요청 중 ACME challenge를 제외한 요청을 HTTPS로
리다이렉트한다. `443`은 TLS를 종료한 뒤 Backend의 `8080`으로 전달한다. Backend와
Batch의 actuator 및 데이터 저장소 포트는 외부에 공개하지 않는다.
공개 API 도메인에서는 `/actuator/health`만 허용하고, `/actuator/prometheus`를
포함한 나머지 Actuator 경로는 Nginx가 `404`로 차단한다. Prometheus 수집은
동일 Docker 네트워크에서 `http://backend:8080/actuator/prometheus`로 접근한다.

MySQL과 Redis가 loopback에서 외부에 노출되지 않고 공유 네트워크에도 연결됐는지
확인한다.

```bash
sudo ss -lntp | grep -E ':(3306|6379)\b'
cd /opt/recommend-food/infra
sudo docker compose ps
sudo docker network inspect recommend-food-private \
  --format '{{range .Containers}}{{println .Name}}{{end}}'
```

저장소의 `deploy/compose.yml`은 Backend와 Batch를 `default`와 `private` 두
네트워크에 연결한다. `default`는 Nginx와 Backend 사이 통신에 사용하고,
`private`은 Backend·Batch와 MySQL·Redis 사이 통신에 사용한다. 운영 연결 주소는
각각 `mysql:3306`, `redis:6379`이며 `host.docker.internal`을 사용하지 않는다.

## 9. GitHub Environment와 변수 등록

GitHub 저장소의 `Settings > Environments`에서 `production` Environment를
생성한다. 필요하면 required reviewer를 설정해 운영 배포 전에 승인을 받는다.

`production` Environment variables에 다음 값을 등록한다.

```text
AWS_DEPLOY_ROLE_ARN=arn:aws:iam::<AWS_ACCOUNT_ID>:role/RecommendFoodGitHubDeployRole
BACKEND_SECRET_ID=<BackendSecretArn>
BATCH_SECRET_ID=<BatchSecretArn>
EC2_INSTANCE_ID=i-xxxxxxxxxxxxxxxxx
FOOD_IMAGES_S3_BUCKET=<공용_이미지_버킷>
FOOD_IMAGES_BASE_URL=<공용_CloudFront_HTTPS_origin>
FOOD_IMAGES_DISTRIBUTION_ID=<공용_CloudFront_배포_ID>
```

이미지 변수는 이미지 스택의 `BucketName`, `FoodImagesBaseUrl`, `DistributionId` 출력값을 사용한다. Backend의 `FOOD_IMAGES_BASE_URL`과 동일한 origin을 지정한다. `publish-food-images` Job은 마지막 성공한 main 서버 배포 이후 변경된 PNG·신규 시드의 이미지만 검증·WebP 변환한 뒤 S3에 게시한다. 동일 객체는 재사용하고 변경된 객체는 이전 S3 버전과 ETag를 확인하여 교체하며 CloudFront 캐시를 무효화한다. 선택된 이미지가 없으면 변환과 이미지용 AWS 호출을 생략한다. 게시 대상이 있을 때 누락된 변수·권한 또는 이미지 제공 검증 실패 시 EC2 배포 Job은 실행되지 않는다.

워크플로는 GitHub Actions 읽기 권한으로 [성공한 workflow run](https://docs.github.com/en/rest/actions/workflow-runs#list-workflow-runs-for-a-workflow)의 `head_sha`를 조회하고 Git 전체 이력으로 비교한다. 직전 push가 아닌 마지막 성공 배포를 기준으로 삼아 중간 배포 실패·여러 커밋의 이미지 변경을 포함한다. API 조회 실패 시 배포를 중단한다. 최초 실행·자동 게시 도입 전 성공 이력·인코더 또는 Pillow 버전 변경은 전체를 선택한다. 원격 유실 복구는 `workflow_dispatch`의 `full_food_images` 옵션으로 전체 게시·검증을 요청한다. 삭제된 음식의 원격 객체는 보존한다.

Backend Docker 이미지와 Docker 빌드 컨텍스트에는 `assets`를 포함하지 않는다. PNG 원본은 Git에 보존하며 GitHub runner에서만 변환한다. `deploy` Job은 컨테이너 빌드와 이미지 게시가 모두 성공한 뒤 실행되므로 신규 음식 Flyway 적용 전에 이미지 제공을 확인한다. 게시 산출물과 교체 복구 이력은 성공·실패와 관계없이 GitHub Actions artifact로 30일간 보존한다. 이미지 삭제는 자동화하지 않는다.

ECR과 EC2, SSM 및 IAM 정책의 리전 자리에는 모두 서울 리전 코드
`ap-northeast-2`를 사용한다.

이 파이프라인은 애플리케이션 secret을 GitHub에 저장하지 않는다. DB, Redis,
JWT, Google과 YouTube 설정은 고객 관리형 KMS 키로 암호화한 Secrets Manager에 둔다.

매일 09:00 한국시간 운영 요약 메일을 사용하려면 `production` Secrets에
`OPS_REPORT_FROM_EMAIL`, `OPS_REPORT_TO_EMAIL`을 등록하고 Variables의
`OPS_REPORT_ENABLED=true`를 설정한다. 기본값은 `false`이며 이 경우 기존 보고서
타이머를 중지하고 설정·발송 이력을 보존한다. 배치 Scheduler와 보고서 예약 판정은
`Asia/Seoul`을 사용하며 JVM 시간대에 의존하지 않는다. `OPS_REPORT_BATCH_TIME_ZONE`은
이전 환경 파일 호환용으로 보존하고 메타데이터 시간대 미설정 시 fallback으로만 사용한다.
`OPS_REPORT_METADATA_TIME_ZONE`은
메타데이터 저장 기준으로 현재 운영에서는 `Asia/Seoul`을 설정한다. SES 주소 인증과 EC2 역할의 제한된
발송 정책, 타이머 점검·중복 복구 절차는 [매일 운영 요약 메일](automation/daily-operations-report.md)을 따른다.

## 10. 첫 배포 실행

앞 단계를 모두 완료한 뒤 배포 관련 변경을 `main`에 반영한다. `main` push 또는
GitHub Actions의 `Server deploy` workflow dispatch로 실행한다.

워크플로는 순서대로 다음 작업을 수행한다.

1. common-module `check`, `javadoc`
2. Backend `test`, `javadoc`
3. Batch `test`, `javadoc`
4. 현재 commit SHA 이미지 존재 여부 확인 후 없는 Docker 이미지만 빌드와 ECR push
5. 공개 배포 파일을 Base64로 인코딩해 SSM으로 EC2에 동기화
6. EC2 역할로 Secrets Manager의 AWSCURRENT 조회, tmpfs 임시 파일 생성과 설정 검증
7. `run-with-secrets.py`가 `/opt/recommend-food/app/deploy.sh`를 한 번 호출해 배포
8. Compose health check 완료까지 대기
9. 오래된 로컬 Docker 이미지 정리

Batch는 Compose에서 Backend의 health 정상 상태를 기다린 뒤 시작한다.
Backend의 Flyway 마이그레이션이 끝나기 전에 새 Batch가 새 스키마를 사용하는 것을 방지한다.

GitHub Actions 로그에서 테스트, ECR push와 SSM command 상태가 모두 성공인지
확인한다.

## 11. 배포 후 검증

EC2에서 컨테이너 상태를 확인한다.

```bash
cd /opt/recommend-food/app
sudo env BACKEND_ENV_FILE=/dev/null BATCH_ENV_FILE=/dev/null docker compose --env-file .deploy.env ps
sudo env BACKEND_ENV_FILE=/dev/null BATCH_ENV_FILE=/dev/null docker compose --env-file .deploy.env logs --tail=100 backend
sudo env BACKEND_ENV_FILE=/dev/null BATCH_ENV_FILE=/dev/null docker compose --env-file .deploy.env logs --tail=100 batch
sudo env BACKEND_ENV_FILE=/dev/null BATCH_ENV_FILE=/dev/null docker compose --env-file .deploy.env logs --tail=100 nginx
```

`ps`·`logs`는 컨테이너를 생성하지 않으므로 Secret 조회 없이 실행한다.
컨테이너를 생성·재생성하는 명령에는 `run-with-secrets.py`를 사용한다.

호스트 내부 health endpoint를 확인한다.

```bash
curl --fail http://127.0.0.1/actuator/health
curl --fail http://127.0.0.1:8081/actuator/health
```

외부 환경에서 EC2 주소 또는 연결한 도메인의 Backend API를 호출한다.

```bash
curl --fail http://<EC2_PUBLIC_ADDRESS>/actuator/health
```

완료 조건:

- Backend, Batch, Nginx가 `running`이며 Backend와 Batch가 `healthy`
- Backend 외부 health check 성공
- Batch health endpoint는 EC2 내부에서만 성공
- `flyway_schema_history`에 성공한 baseline 버전 `1` 존재
- Backend 로그에 Hibernate schema validation 오류 없음

## 12. 실패 시 rollback과 수동 복구

새 컨테이너의 health check가 실패하면 `deploy.sh`가 `.deploy.previous.env`의 직전
이미지 태그로 자동 복구를 시도한다. 상태를 확인한다.

```bash
cd /opt/recommend-food/app
sudo env BACKEND_ENV_FILE=/dev/null BATCH_ENV_FILE=/dev/null docker compose --env-file .deploy.env ps
```

자동 복구가 실패했다면 직전 설정으로 수동 복구한다.

```bash
cd /opt/recommend-food/app
cp .deploy.previous.env .deploy.env
sudo -E python3 run-with-secrets.py docker compose --env-file .deploy.env pull
sudo -E python3 run-with-secrets.py docker compose --env-file .deploy.env up -d --remove-orphans --wait
```

Flyway migration이 이미 적용된 뒤 애플리케이션만 rollback하면 이전 코드와 새
스키마의 호환성이 깨질 수 있다. 모든 migration은 최소 한 버전 이상 이전 코드와
호환되는 expand/contract 방식으로 작성한다. 데이터 복원이 필요하면 자동으로
처리하지 말고 서비스 중지, 영향 범위 확인과 백업 검증 후 별도 복구 절차를 따른다.

## 13. HTTPS 인증서와 자동 갱신

가비아 DNS의 `api.meochuri.xyz`와 `meochuri.xyz` A 레코드가 EC2 Elastic IP를
가리키고 보안 그룹의 `80`, `443`이 열린 상태에서 배포한다. GitHub `production` Environment 변수에
Let's Encrypt 만료 알림을 받을 이메일을 다음 이름으로 등록한다.

```text
TLS_EMAIL=<운영 이메일>
```

배포 스크립트는 인증서가 없는 최초 실행에서 하루짜리 임시 인증서를 만들어
Nginx를 먼저 기동한다. 이후 `tls.sh issue`가 HTTP-01 webroot challenge로
`api.meochuri.xyz`와 `meochuri.xyz`를 포함하는 SAN 인증서를 발급하고 실제 인증서로
교체한 뒤 Nginx를 reload한다. 기존 `api.meochuri.xyz` 단일 인증서가 있으면 같은
인증서 이름을 유지하면서 `meochuri.xyz`를 추가한 확장 인증서로 교체한다.
인증서와 Certbot 상태는 각각 다음 EC2 경로에만 저장하며 Git에 포함하지 않는다.

```text
/opt/recommend-food/app/nginx/certs
/opt/recommend-food/app/certbot/conf
```

`certbot/conf`과 Nginx 인증서 디렉터리는 운영 계정만 접근하도록 제한한다.
HTTP-01 challenge webroot인 `certbot/www`는 Nginx worker가 challenge 파일을 읽을 수
있도록 디렉터리 모드를 `755`로 유지하되 challenge 파일 외 용도로 사용하지 않는다.

### 13.1 자동 갱신 타이머

`tls.sh install-timer`는 EC2에 다음 systemd unit을 생성하고 timer를 즉시
활성화한다.

```text
/etc/systemd/system/recommend-food-certbot-renew.service
/etc/systemd/system/recommend-food-certbot-renew.timer
```

timer의 `OnCalendar=*-*-* 03,15:17:00`은 EC2 시스템 시간대 기준으로 매일
03:17과 15:17에 실행을 예약한다. 현재 운영 EC2의 시스템 시간대가 UTC라면 UTC
기준이며, `RandomizedDelaySec=1800`에 따라 실제 실행은 예약 시각 이후 최대 30분
범위에서 분산된다. `Persistent=true`이므로 인스턴스가 중지돼 놓친 실행은 다음
기동 후 보충 실행된다.

service는 `/opt/recommend-food/app/tls.sh renew`를 oneshot으로 실행한다. Certbot은
갱신 시점에 도달한 인증서만 갱신하며, 스크립트는 인증서를 Nginx 운영 경로로
복사한 다음 `nginx -t`가 성공한 경우에만 Nginx를 reload한다. 갱신 또는 설정
검증이 실패하면 실행 중인 Nginx 프로세스는 reload하지 않고 service가 실패 상태를
반환한다.

최초 발급 후 timer를 설치하고 활성화 상태와 다음 실행 시각을 확인한다.

```bash
cd /opt/recommend-food/app
sudo ./tls.sh install-timer
sudo systemctl is-enabled recommend-food-certbot-renew.timer
sudo systemctl is-active recommend-food-certbot-renew.timer
sudo systemctl status recommend-food-certbot-renew.timer --no-pager
sudo systemctl list-timers recommend-food-certbot-renew.timer --no-pager
```

정상 상태는 `enabled`, `active`와 status의 `active (waiting)`이며, list-timers에
다음 실행 시각과 `recommend-food-certbot-renew.service`가 표시되어야 한다.

운영 인증서에 영향을 주지 않는 Certbot staging 갱신과 최근 실행 로그를 확인한다.

```bash
cd /opt/recommend-food/app
sudo ./tls.sh dry-run
sudo journalctl -u recommend-food-certbot-renew.service -n 100 --no-pager
```

dry-run 실패 시 `80` 포트의 외부 접근, `api.meochuri.xyz` DNS, ACME challenge
webroot의 `755` 권한과 Nginx 로그를 순서대로 확인한다. timer 실패는 인증서 만료로
이어질 수 있으므로 service 실패 알림과 별도의 인증서 만료 모니터링을 운영한다.

### 13.2 HTTPS 동작 검증

배포 후 HTTP 리다이렉트와 HTTPS health endpoint를 외부에서 검증한다.

```bash
curl -I http://api.meochuri.xyz/actuator/health
curl --fail https://api.meochuri.xyz/actuator/health
```

첫 명령은 HTTPS 위치를 포함한 `301`, 두 번째 명령은 `{"status":"UP"}` 응답이어야
한다. HSTS는 HTTPS 응답에만 포함된다.

## 14. 운영 점검 항목

- ECR lifecycle policy로 오래된 이미지 정리
- MySQL 정기 백업과 실제 복원 훈련
- CloudWatch 또는 Prometheus 기반 health, JVM, 디스크 알림
- EC2 루트 볼륨과 Docker 로그 사용량 감시
- GitHub Environment 배포 승인과 branch protection 설정
- AWS IAM 역할의 최소 권한 정기 검토
- Nginx TLS 인증서 만료 알림
- Flyway migration의 staging 사전 검증
