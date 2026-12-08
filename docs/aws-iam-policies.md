# AWS IAM 정책 목록

음식 관리 분리 이후 Batch는 이미지 저장소에 접근하지 않으므로 이미지 읽기 권한이 필요하지 않다.
기존 Batch 이미지 읽기 정책 파일과 실제 IAM 연결은 전환 기록으로 보존하며 자동 삭제하지 않는다.
이미지 게시 역할의 권한은 별도로 유지한다.

이 문서는 음식 추천 서비스의 IAM 정책 계약과 역할별 연결 기준을 정리한다.
실제 생성·연결·로그인·권한 검증 결과는 [Notion AWS 초기 구축 이력](https://app.notion.com/p/41902e5184fb81198de8d23a3fd4acb4)에서 관리한다.
아래 연결 대상은 설계 기준이며 현재 AWS의 연결·검증 상태를 조회한 결과가 아니다. 실제 AWS 계정 ID와 EC2 instance ID는 문서에 고정하지 않고 다음
placeholder를 사용한다.

```text
<AWS_ACCOUNT_ID>: 배포 대상 AWS 계정의 12자리 ID
<EC2_INSTANCE_ID>: 배포 대상 EC2 instance ID
```

모든 리소스는 서울 리전 `ap-northeast-2`를 기준으로 한다.

사용자별 연결 정책, 인라인 정책과 권한 범위의 과거 조사 결과는
[Notion AWS 권한 조사 기록](https://app.notion.com/p/41902e5184fb81ab81e6e2b91e65e710)을 참고한다. 기존 AWS 관리형 정책 중에는
리전·프로젝트 한정 조건 없이 `Resource: *`를 허용하는 정책도 있으므로 구분한다.

## 역할별 정책 기준

| 정책 | 유형 | 연결 기준 | 용도 |
| --- | --- | --- | --- |
| `RecommendFoodEcrBootstrap` | 고객 관리형 | ECR 초기 구성용 관리 주체 | CloudShell 실행, ECR 저장소 2개 생성·조회. 사용 후 필요성 재검토 |
| `RecommendFoodEcrPull` | 고객 관리형 | `recommend-food-ec2-role` | EC2에서 Backend·Batch 이미지 pull |
| `RecommendFoodGitHubDeploy` | 고객 관리형 | `RecommendFoodGitHubDeployRole` | GitHub Actions의 ECR push·SSM 배포 |
| `AmazonSSMManagedInstanceCore` | AWS 관리형 | `recommend-food-ec2-role` | EC2를 Systems Manager managed node로 운영 |
| 공용 스택 `BatchReadPolicyArn` | 고객 관리형 | 전환 이전 Batch 실행 역할 | 과거 이미지 읽기 정책. 신규 Batch에서는 불필요 |
| 공용 스택 `UploadPolicyArn` | 고객 관리형 | `RecommendFoodGitHubDeployRole` | 배포 시 WebP 게시·이전 버전 검증. 삭제 권한 없음 |
| 공용 스택 `InvalidationPolicyArn` | 고객 관리형 | `RecommendFoodGitHubDeployRole` | 배포 대상 CloudFront 조회·캐시 무효화 |
| `RecommendFoodInfrastructureManagement` | 고객 관리형 | 음식 이미지 인프라 관리 주체 | 기존 스택·관련 정책 버전 관리 |
| `RecommendFoodApplicationSecretsManagement` | 고객 관리형 | `RecommendFoodAdmin` | 운영 Secrets 스택·태그 제한 KMS·Secret 등록 및 CloudFormation 경유 EC2 역할 inline 정책 관리 |
| `recommend-food-prod-read-application-secrets` | 역할 inline | `recommend-food-ec2-role` | 운영 Secret 두 개 조회와 지정 KMS 키의 서비스·암호화 컨텍스트 제한 복호화 |
| `RecommendFoodBatchDevRead` | Identity Center inline | 전환 이전 개발 읽기 전용 SSO 주체 | 과거 이미지 조회 정책. 신규 Batch에서는 불필요 |
| `RecommendFoodPrivacyAuditRead` | Identity Center inline, 생성·프로비저닝 완료 | `ssoPrivacyAuditUser`, 운영 계정 1개에 직접 할당 | 서울 개인정보 로그 2개와 이름 지정 감사 경보·이력 조회 확인. 전체 경보 목록·다른 경보·리전·로그·Secrets 목록 조회 거부 확인 |

### 상시 감사 SSO 사용자

2026-12-05 상시 감사 사용자 1개 추가 요청에 따라 사용자명 `ssoPrivacyAuditUser`,
권한 세트 `RecommendFoodPrivacyAuditRead`, 세션 `PT1H`, 별도 CLI 프로파일
`recommend-food-privacy-audit-read`를 준비한다. MFA는 기존 Identity Center 정책을 확인하고
소유자가 직접 등록한다. 비밀번호·MFA 복구 수단·장기 access key는 에이전트가 생성하거나 보관하지 않는다.

정책 원본은 [`deploy/privacy-audit-read-sso-policy.json`](../deploy/privacy-audit-read-sso-policy.json)이다.
실제 AWS 계정 ID는 적용 시 치환하며 저장소에는 기록하지 않는다. 운영 계정에 이 권한 세트만
직접 할당하고 다른 그룹이나 기존 DB·Batch·부하 테스트 권한을 추가하지 않는다. 같은 이름의
사용자·권한 세트가 이미 있으면 생성·덮어쓰기를 중단하고 기존 할당·정책을 먼저 비교한다.

허용 범위는 서울 `/meochuri/prod/internet-access`, `/meochuri/prod/privacy-audit`의
로그 스트림·이벤트 조회와 `meochuri-prod-privacy-audit-export` 경보·이력 조회다.
`DescribeLogGroups`는 리소스별 제한을 지원하지 않아 서울 로그 그룹의 메타데이터 목록은
볼 수 있으나 다른 그룹의 이벤트는 명시적으로 거부한다. 지원하지 않는 서비스 호출도 명시적
거부하며 Secrets, DB 터널, SSM 임의 명령, 로그 삭제·보관기간 변경과 권한 관리는 포함하지 않는다.
Logs Insights 쿼리·Live Tail·대시보드 전체 기능 대신 로그 이벤트 조회 API를 사용한다.

관리자 인증 후 Identity Center 인스턴스·디렉터리 유형·기존 사용자·그룹·운영 계정 할당을
확인하고 생성한다. 외부 IdP/SCIM 관리 디렉터리라면 원본 IdP에서 사용자를 추가한다.
새 이메일 주소를 임의 추정하지 않는다. 생성 후 사용자 ID·권한 세트·운영 계정의 실제 할당,
추가 관리형/inline 정책·그룹 상속 없음과 1시간 세션을 재조회한다. 로그인 후 허용 로그 조회,
다른 로그·SSM·Secrets·변경 동작의 정책 평가를 검증한다. 금지된 삭제·변경을 운영 리소스에
실제로 시도하지 않고 IAM 정책 시뮬레이션을 사용한다.

2026-12-06 콘솔에서 서울 Identity Center directory와 기존 사용자 3명·권한 세트 3개를
확인했고, 같은 이름의 감사 사용자·권한 세트가 없는 상태에서 `RecommendFoodPrivacyAuditRead`를
생성했다. 생성 성공 메시지와 상세 화면에서 1시간 세션, inline 정책 설정, AWS 관리형 정책 0개,
고객 관리형 정책 0개, 계정 할당 0개와 `Not provisioned` 상태를 확인했다.
생성에 사용한 inline 정책은 원본의 계정 ID placeholder를 운영 계정 값으로 치환한 내용이다.
루트 관리 콘솔에서 설정했으며 루트 CloudShell 명령은 실행하지 않았다.
같은 날 사용자가 지정한 이메일로 `ssoPrivacyAuditUser`를 생성했다. 생성 성공 메시지와
사용자 상세에서 그룹 0개, 계정 할당 0개와 당시 MFA 기기 0개를 확인했다. 비밀번호 설정
안내는 AWS의 이메일 발송 경로를 사용했으며 비밀번호 원문은 에이전트가 입력·보관하지 않았다.
사용자의 비밀번호 설정 완료 안내 후 새 사용자 포털의 AWS 계정 0개 상태를 확인했다.
관리 콘솔에서는 운영 계정 한 개와 `RecommendFoodPrivacyAuditRead`만 선택한 최종 할당
화면을 준비했다.

사용자가 최종 할당을 완료한 뒤 콘솔에서 운영 계정 1개, 적용 권한 세트 1개
(`RecommendFoodPrivacyAuditRead`), 직접 할당 `Yes`와 `Provisioned`를 재확인했다.
추가 AWS 관리형·고객 관리형 정책은 각각 0개이며 inline 정책은 준비한 허용·거부 범위와
일치한다. 사용자 상세에서 그룹 0개, MFA 기기 1개, 이메일 `Verified`와 활성 세션을 확인했다.
새 사용자 포털을 새로고침한 뒤 운영 계정과 감사 읽기 역할만 표시되는 것을 확인했고,
해당 역할로 실제 콘솔 로그인한 호출 주체도 확인했다. 서울 CloudWatch 로그 관리 화면은
로그 그룹은 인프라 배포 전 0개였고, 같은 날 로그 인프라 배포 후 두 지정 그룹과 120일·400일
보관 설정을 감사 역할로 재확인했다. 당시에는 이벤트·경보 조회와 금지 작업을 검증하지 않았다.

2026-12-07 감사 역할로 지정 로그 그룹의 검증용 접근 기록·heartbeat와 배포 후 Nginx 기록을
조회했다. 2026-12-08에는 기존 AWS 설정을 보존한 임시 CLI 프로파일로 감사 역할을 인증하고,
이름을 지정한 경보 조회와 이력 5건 조회 성공, 경보 `OK`·알림 동작 활성화를 확인했다.
읽기 전용 API로 전체 경보 목록·다른 경보·다른 리전·다른 로그 그룹·Secrets 목록 조회의
접근 거부도 확인했다. 삭제·쓰기·SSM 세션 시작은 실행 검증하지 않았다.
영구 `recommend-food-privacy-audit-read` 프로파일은 아직 등록하지 않았다.

감사 역할의 CloudWatch 콘솔은 보조 그래프의 `GetMetricData`와 전체 경보 조회를 요청해
권한 오류가 표시될 수 있다. 지정 로그 이벤트 조회와 이름 지정 경보 API는 정상 동작한다.
콘솔 전체 기능을 위해 권한을 확대하지 않고 아래 운영 문서의 이름 지정 CLI 조회를 사용한다.
[DescribeAlarms 공식 문서](https://docs.aws.amazon.com/AmazonCloudWatch/latest/APIReference/API_DescribeAlarms.html)는
복합 경보 조회에 `Resource: *` 범위가 필요하다고 명시한다.
지정 지표 경보만 확인하는 현재 범위에는 복합 경보·전체 목록·지표 원문 조회를 추가하지 않는다.

### 운영 Secret 관리 권한

정책 원본은 [`deploy/application-secrets-management-policy.json`](../deploy/application-secrets-management-policy.json)이다.
2026-11-24 사용자 승인 후 정책 `v1` 생성·관리 사용자 연결과 원본 일치를 확인했다.
기존 이미지 관리 권한은 보존했다. 같은 날 후속 사용자 승인으로 관리 사용자 세션에서
운영 Secrets 스택을 생성했고 `CREATE_COMPLETE`를 확인했다. EC2 inline 조회 정책의
실제 본문과 승인한 Secret·KMS 범위를 대조했다. Secret 값 이관과 EC2 역할의 실제
조회·복호화 검증은 아직 수행하지 않았다.
대상·조건과 검증 범위는 [Secrets Manager·KMS 전환](application-secrets-manager.md)을 따른다.

### 음식 이미지 관리·게시·읽기 권한

관리 정책 원본은 [`deploy/food-image-infrastructure-management-policy.json`](../deploy/food-image-infrastructure-management-policy.json)이다.
`<AWS_ACCOUNT_ID>`와 `<FOOD_IMAGES_DISTRIBUTION_ID>`는 대상 환경 값으로 치환하고 실제 식별자는 저장소에 기록하지 않는다.
서울 리전의 기존 `recommend-food-images-*` 스택·변경 세트·갱신, 같은 접두사의 IAM 정책 버전 관리,
지정 CloudFront 조회와 서울 CloudShell 범위다. ECR·EC2·RDS 등 전체 프로젝트 관리 권한으로 해석하지 않는다.
S3 객체 데이터 접근, IAM 사용자·역할 생성·정책 연결, 관리 정책 자체 변경, `iam:PassRole`,
스택 삭제·CloudFront 수정은 포함하지 않는다. 대상 정책 버전 변경이 연결 주체의 권한에 미치는 영향과
스택 하위 리소스 작업 권한은 변경 세트와 실제 정책에서 확인한다.

Batch 읽기·업로드·캐시 무효화 정책은 [`deploy/food-images-stack.json`](../deploy/food-images-stack.json)에 정의한다.
개발·운영 공용 리소스의 스택 Outputs ARN을 사용하며 역할별 최소 권한과 현재 연결을 확인한다.
게시 검증에는 버킷 한정 `s3:GetBucketVersioning`, 배포 한정 `cloudfront:GetDistribution` 등이 필요하며
상세 기준은 [승인 이미지 게시](food-image-publication.md)와 [배포·교체 확인](food-image-publication.md#배포교체-확인)을 따른다.

업로드 주체의 CloudShell 정책은 [`deploy/food-images-cloudshell-policy.json`](../deploy/food-images-cloudshell-policy.json),
개발 읽기 SSO 정책은 [`deploy/food-images-batch-dev-sso-policy.json`](../deploy/food-images-batch-dev-sso-policy.json)이다.
읽기 전용 SSO는 기존 DB 터널 권한·세션과 분리한다. 실제 허용 동작·세션 시간·연결 대상은 현재 설정으로 확인한다.
과거 S3 실검증은 [Notion S3 이전 기록](https://app.notion.com/p/6cc02e5184fb83db87e8015b1f88edf8)을 참고한다.

## 1. RecommendFoodEcrBootstrap

관리 작업용 IAM 사용자가 AWS CloudShell을 열고 지정된 ECR 저장소만 생성·조회할
수 있도록 허용한다.

```json
{
  "Version": "2012-10-17",
  "Statement": [
    {
      "Sid": "UseCloudShell",
      "Effect": "Allow",
      "Action": [
        "cloudshell:CreateEnvironment",
        "cloudshell:CreateSession",
        "cloudshell:GetEnvironmentStatus",
        "cloudshell:StartEnvironment",
        "cloudshell:PutCredentials"
      ],
      "Resource": "*"
    },
    {
      "Sid": "CreateRecommendFoodRepositories",
      "Effect": "Allow",
      "Action": "ecr:CreateRepository",
      "Resource": [
        "arn:aws:ecr:ap-northeast-2:<AWS_ACCOUNT_ID>:repository/recommend-food-backend",
        "arn:aws:ecr:ap-northeast-2:<AWS_ACCOUNT_ID>:repository/recommend-food-batch"
      ]
    },
    {
      "Sid": "DescribeEcrRepositories",
      "Effect": "Allow",
      "Action": "ecr:DescribeRepositories",
      "Resource": "*"
    }
  ]
}
```

ECR 저장소 생성이 끝난 뒤에도 같은 IAM 사용자로 CloudShell을 계속 사용한다면
CloudShell 권한은 유지한다. `ecr:CreateRepository`가 더 이상 필요하지 않으면
별도의 CloudShell 기본 정책으로 분리하거나 해당 statement를 제거한다.

## 2. RecommendFoodEcrPull

EC2 instance role이 배포 이미지 저장소에 로그인하고 Backend·Batch 이미지를
pull할 수 있도록 허용한다.

```json
{
  "Version": "2012-10-17",
  "Statement": [
    {
      "Sid": "GetEcrAuthorizationToken",
      "Effect": "Allow",
      "Action": "ecr:GetAuthorizationToken",
      "Resource": "*"
    },
    {
      "Sid": "PullRecommendFoodImages",
      "Effect": "Allow",
      "Action": [
        "ecr:BatchCheckLayerAvailability",
        "ecr:GetDownloadUrlForLayer",
        "ecr:BatchGetImage"
      ],
      "Resource": [
        "arn:aws:ecr:ap-northeast-2:<AWS_ACCOUNT_ID>:repository/recommend-food-backend",
        "arn:aws:ecr:ap-northeast-2:<AWS_ACCOUNT_ID>:repository/recommend-food-batch"
      ]
    }
  ]
}
```

연결 대상:

```text
IAM Role: recommend-food-ec2-role
```

다음 명령에서 `Login Succeeded`가 반환되는지 현재 실행 주체로 확인한다.

```bash
aws ecr get-login-password --region ap-northeast-2 \
  | sudo docker login \
      --username AWS \
      --password-stdin <AWS_ACCOUNT_ID>.dkr.ecr.ap-northeast-2.amazonaws.com
```

이 정책과 `AmazonSSMManagedInstanceCore`는 운영 배포 중 계속 필요하므로 제거하지
않는다.

## 3. RecommendFoodGitHubDeploy

GitHub Actions의 배포 Role이 Backend·Batch 이미지를 push하고 지정된 EC2 한 대에
`AWS-RunShellScript` 문서로 배포 명령을 전송하도록 허용한다.

```json
{
  "Version": "2012-10-17",
  "Statement": [
    {
      "Sid": "GetEcrAuthorizationToken",
      "Effect": "Allow",
      "Action": "ecr:GetAuthorizationToken",
      "Resource": "*"
    },
    {
      "Sid": "PushRecommendFoodImages",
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
        "arn:aws:ecr:ap-northeast-2:<AWS_ACCOUNT_ID>:repository/recommend-food-backend",
        "arn:aws:ecr:ap-northeast-2:<AWS_ACCOUNT_ID>:repository/recommend-food-batch"
      ]
    },
    {
      "Sid": "DeployToRecommendFoodInstance",
      "Effect": "Allow",
      "Action": "ssm:SendCommand",
      "Resource": [
        "arn:aws:ssm:ap-northeast-2::document/AWS-RunShellScript",
        "arn:aws:ec2:ap-northeast-2:<AWS_ACCOUNT_ID>:instance/<EC2_INSTANCE_ID>"
      ]
    },
    {
      "Sid": "ReadDeploymentCommandResult",
      "Effect": "Allow",
      "Action": "ssm:GetCommandInvocation",
      "Resource": "*"
    }
  ]
}
```

연결 대상:

```text
IAM Role: RecommendFoodGitHubDeployRole
```

Role의 신뢰 정책은 권한 정책과 별도로 관리한다. GitHub OIDC Provider, 저장소와
`production` Environment만 Role을 맡을 수 있도록 제한한다.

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
          "token.actions.githubusercontent.com:sub": "repo:kdj9878/food-recommand-app:environment:production"
        }
      }
    }
  ]
}
```

## 4. AmazonSSMManagedInstanceCore

AWS가 관리하는 정책으로, EC2 instance role `recommend-food-ec2-role`에 연결한다.
EC2가 Systems Manager managed node로 등록되고 SSM 명령을 수신하는 데
필요하다.

이 정책은 GitHub 배포 Role에 연결하지 않는다. GitHub Role은
`RecommendFoodGitHubDeploy`의 제한된 `ssm:SendCommand` 권한만 사용한다.

## 정책 점검 원칙

- 사용자, EC2와 GitHub Actions 사이에 정책을 공유하지 않고 책임별로 분리
- ECR 권한은 Backend·Batch 저장소 두 개의 ARN으로 제한
- SSM 실행 대상은 운영 EC2 한 대와 `AWS-RunShellScript` 문서로 제한
- GitHub Role의 신뢰 주체는 저장소와 `production` Environment로 제한
- IAM 사용자와 EC2에 장기 access key 저장 금지
- 정책 변경 후 IAM Policy Simulator 또는 실제 최소 동작으로 검증
- 사용이 끝난 bootstrap 권한은 유지 필요성을 검토한 뒤 축소
- 사용자별 현재 연결 정책·연결 방식·리소스·리전·조건과 MFA·자격 증명 상태는 변경 전에 재확인. 과거 조사 결과를 현재 실효 권한으로 간주하지 않음
- SCP·리소스 정책·세션 정책·명시적 Deny를 함께 검토하고, 콘솔 사용자 권한·EC2 역할·DB SQL 권한을 구분
- 관리·이미지 업로드·Batch 읽기·DB 터널 주체와 세션을 분리하고 기존 ECR·SSM·DB 터널 권한 보존
- 권한 변경 결과는 정책 이름·연결 방식·허용 범위·검증한 동작과 미검증 항목을 Notion 기록에 남기고 정책 원본과 대조. 실제 식별자·인증정보는 기록하지 않음
