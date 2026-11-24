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
