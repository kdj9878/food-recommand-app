# AWS IAM 정책 목록

이 문서는 음식 추천 서비스의 배포 준비 과정에서 생성한 IAM 정책과 연결 대상을
정리한다. 실제 AWS 계정 ID와 EC2 instance ID는 문서에 고정하지 않고 다음
placeholder를 사용한다.

```text
<AWS_ACCOUNT_ID>: 배포 대상 AWS 계정의 12자리 ID
<EC2_INSTANCE_ID>: 배포 대상 EC2 instance ID
```

모든 리소스는 서울 리전 `ap-northeast-2`를 기준으로 한다.

## 정책 현황

| 정책 | 유형 | 연결 대상 | 상태 | 용도 |
| --- | --- | --- | --- | --- |
| `RecommendFoodEcrBootstrap` | 고객 관리형 | CloudShell 관리용 IAM 사용자 | 생성·연결 완료 | CloudShell 실행, ECR 저장소 2개 생성·조회 |
| `RecommendFoodEcrPull` | 고객 관리형 | `recommend-food-ec2-role` | 생성·연결·로그인 검증 완료 | EC2에서 Backend·Batch 이미지 pull |
| `RecommendFoodGitHubDeploy` | 고객 관리형 | `RecommendFoodGitHubDeployRole` | 정책 생성 완료, Role 연결 예정 | GitHub Actions의 ECR push와 SSM 배포 |
| `AmazonSSMManagedInstanceCore` | AWS 관리형 | `recommend-food-ec2-role` | 기존 연결 유지 | EC2를 Systems Manager managed node로 운영 |

음식 이미지용 Batch 읽기·업로드·캐시 무효화 정책 3개는
[`deploy/food-images-stack.json`](../deploy/food-images-stack.json)에 정의되어 있다.
개발 스택의 정책 3개는 2026-10-22 생성했으며 역할 연결은 아직 수행하지 않았다.
운영 정책은 생성 전이다. 환경별 CloudFormation 출력의 ARN을 사용한다.
환경별 생성과 역할 연결은 [음식 이미지 인프라 구성](food-image-infrastructure.md)을 따른다.
2026-10-23 템플릿에 추가한 게시 검증용 `s3:GetBucketVersioning`·`cloudfront:GetDistribution`은
아직 실제 개발 정책에 반영하지 않았다. [승인 이미지 게시 절차](food-image-publication.md)를 따른다.

음식 이미지 업로드 작업용 CloudShell 권한은
[`deploy/food-images-cloudshell-policy.json`](../deploy/food-images-cloudshell-policy.json)이다.
2026-10-22 사용자 승인 후 업로드 작업용 IAM 사용자에 별도 inline 정책으로 추가하고 재조회 검증했다.
[개발 이미지 업로드 절차](food-image-upload.md)에서 대상과 실행 범위를 확인한다.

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

다음 검증에서 `Login Succeeded`를 확인했다.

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

AWS가 관리하는 정책으로, EC2 instance role `recommend-food-ec2-role`에 연결되어
있다. EC2가 Systems Manager managed node로 등록되고 SSM 명령을 수신하는 데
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
