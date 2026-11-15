# AWS IAM 정책 목록

이 문서는 음식 추천 서비스의 배포 준비 과정에서 생성한 IAM 정책과 연결 대상을
정리한다. 실제 AWS 계정 ID와 EC2 instance ID는 문서에 고정하지 않고 다음
placeholder를 사용한다.

```text
<AWS_ACCOUNT_ID>: 배포 대상 AWS 계정의 12자리 ID
<EC2_INSTANCE_ID>: 배포 대상 EC2 instance ID
```

모든 리소스는 서울 리전 `ap-northeast-2`를 기준으로 한다.

사용자별 연결 정책, 인라인 정책과 권한 범위의 과거 조사 결과는
[Notion AWS 권한 조사 기록](https://app.notion.com/p/41902e5184fb81ab81e6e2b91e65e710)을 참고한다. 기존 AWS 관리형 정책 중에는
리전·프로젝트 한정 조건 없이 `Resource: *`를 허용하는 정책도 있으므로 구분한다.

2026-10-24 로컬 Batch 검증용 SSO 권한 세트 `RecommendFoodBatchDevRead`를 별도
`ssoBatchDevUser`에게 할당했다. 기존 `ssoDbAccessUser`의 개발 읽기 할당은 해제하고
DB 터널 할당만 유지했다. 정책 원본은
[`deploy/food-images-batch-dev-sso-policy.json`](../deploy/food-images-batch-dev-sso-policy.json)이며,
개발 이미지 `GetObject`와 개발 버킷 `ListBucket`만 허용한다. 세션은 1시간이다.
이 정책은 Identity Center의 inline policy로 배포하며 기존 DB 터널 권한과 분리한다.
실제 로컬 검사와 정책 시뮬레이션 결과는 [Notion S3 이전 기록](https://app.notion.com/p/6cc02e5184fb83db87e8015b1f88edf8)을 참고한다.

## 정책 현황

| 정책 | 유형 | 연결 대상 | 상태 | 용도 |
| --- | --- | --- | --- | --- |
| `RecommendFoodEcrBootstrap` | 고객 관리형 | 기존 `AWSMNGUser` 삭제 완료 | 정책 유지·연결 대상 재점검 필요 | CloudShell 실행, ECR 저장소 2개 생성·조회 |
| `RecommendFoodEcrPull` | 고객 관리형 | `recommend-food-ec2-role` | 생성·연결·로그인 검증 완료 | EC2에서 Backend·Batch 이미지 pull |
| `RecommendFoodGitHubDeploy` | 고객 관리형 | `RecommendFoodGitHubDeployRole` | 정책 생성 완료, Role 연결 예정 | GitHub Actions의 ECR push와 SSM 배포 |
| `AmazonSSMManagedInstanceCore` | AWS 관리형 | `recommend-food-ec2-role` | 기존 연결 유지 | EC2를 Systems Manager managed node로 운영 |
| 공용 스택 `BatchReadPolicyArn` | 고객 관리형 | `recommend-food-ec2-role` | 2026-10-24 사용자 승인 후 연결·역할 기반 WebP HEAD 확인 | 공용 음식 이미지 경로 읽기·버킷 목록 조회 |
| `RecommendFoodInfrastructureManagement` | 고객 관리형 | `RecommendFoodAdmin` | 사용자 생성·정책 연결 완료 | 기존 음식 이미지 스택과 관련 정책 버전 관리 |

### 프로젝트 관리 사용자 준비 (2026-10-23)

`S3IAMUser`는 이미지 업로드·조회 작업을 담당하고, 별도 관리 사용자
`RecommendFoodAdmin`을 생성했다. 사용자 승인 후 root 관리 세션에서 생성했으며
사용자 상세 화면에서 `RecommendFoodInfrastructureManagement` 정책 한 개의 연결을 확인했다.
소유자의 직접 설정 후 콘솔 접근 `Enabled with MFA`, MFA 1개와 access key 0개를 확인했다.
이후 새 관리 사용자로 로그인하고 서울 CloudShell에서 STS 호출 주체가
`RecommendFoodAdmin`임을 확인했다. 개발 스택 `DescribeStacks`·`GetTemplate`과
지정 CloudFront `GetDistribution` 조회가 성공했다. 스택은 `CREATE_COMPLETE`,
배포는 `Deployed`·활성 상태였다.

정책 원본은
[`deploy/food-image-infrastructure-management-policy.json`](../deploy/food-image-infrastructure-management-policy.json)이다.
AWS 입력 시 `<AWS_ACCOUNT_ID>`와 `<FOOD_IMAGES_DISTRIBUTION_ID>`를 대상 환경 값으로
치환한다. 실제 식별자는 저장소에 기록하지 않는다. 고객 관리형 정책 생성 성공은
확인했다. 새 사용자로 조회·변경 세트 생성·실행을 검증했고 개발 스택 정책 갱신이
`UPDATE_COMPLETE`로 완료됐다. 업로드·캐시 무효화 정책의 기본 버전은 각각 `v2`다.
갱신 직후 연결 대상은 모두 0개였고, 이후 사용자 승인으로 업로드 정책을 `S3IAMUser`에
연결하고 기존 `AmazonS3FullAccess`는 해제했다. 캐시 무효화 정책은 미연결 상태다.

초기 권한은 서울 리전의 기존 `recommend-food-images-*` 스택 조회·변경 세트·갱신,
같은 접두사의 IAM 정책 버전 관리, 지정한 CloudFront 배포 조회와 서울 CloudShell 사용이다.
스택 갱신이 허용되어도 하위 리소스 작업 권한이 추가로 필요할 수 있으므로 변경 세트를
검토하고 현재 허용 범위의 정책 갱신부터 수행한다. 전체 프로젝트 인프라 생성 권한은 아니며,
ECR·EC2·RDS 등의 관리 권한은 실제 후속 작업에 필요한 범위를 검토해 별도로 추가한다.

S3 객체 데이터 접근, IAM 사용자·역할 생성이나 정책 연결, 관리 사용자 자신의 정책 변경,
`iam:PassRole`, 스택 삭제와 CloudFront 배포 수정 권한은 이 정책에 포함하지 않는다.
다만 대상 음식 이미지 정책의 내용을 바꿀 수 있으므로 해당 정책이 연결된 실행 주체의
권한에도 영향을 줄 수 있다. 관리 사용자 준비 이후 별도 사용자 승인으로
`S3IAMUser`의 전체 S3 권한을 개발 음식 이미지 업로드 정책으로 교체했다.

사용자는 자격 증명 없이 생성한 뒤 권한 있는 관리 세션에서 소유자가 직접 콘솔 비밀번호와
MFA를 설정했다. Access key는 발급하지 않는다. 새 사용자 로그인,
CloudShell의 호출 주체와 대상 스택 조회를 확인했으며 이후 작업도 이 관리 세션에서 수행한다.

음식 이미지용 Batch 읽기·업로드·캐시 무효화 정책 3개는
[`deploy/food-images-stack.json`](../deploy/food-images-stack.json)에 정의되어 있다.
개발 스택의 정책 3개는 2026-10-22 생성했다. 현재 이 버킷·CloudFront는 개발·운영 공용이며,
2026-10-24 Batch 읽기 정책을 운영 EC2 역할에 연결했다.
업로드 정책은 2026-10-23 `S3IAMUser`에 직접 연결했다.
별도 운영 버킷·정책을 만들지 않고 공용 스택 출력의 ARN을 사용한다.
인프라 구성은 [`deploy/food-images-stack.json`](../deploy/food-images-stack.json),
역할 연결·접근 확인은 [이미지 배포·교체 확인](food-image-publication.md#배포교체-확인)을 따른다.
2026-10-23 템플릿에 추가한 게시 검증용 `s3:GetBucketVersioning`·`cloudfront:GetDistribution`은
실제 개발 정책에 반영했다. [승인 이미지 게시 절차](food-image-publication.md)를 따른다.

음식 이미지 업로드 작업용 CloudShell 권한은
[`deploy/food-images-cloudshell-policy.json`](../deploy/food-images-cloudshell-policy.json)이다.
2026-10-22 사용자 승인 후 업로드 작업용 IAM 사용자에 별도 inline 정책으로 추가하고 재조회 검증했다.
[Notion S3 이전 기록](https://app.notion.com/p/6cc02e5184fb83db87e8015b1f88edf8)에서 당시 대상과 실행 범위를 확인한다.
현재 신규·교체 게시 절차는 [승인 이미지 게시](food-image-publication.md)를 따른다.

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
- 사용자별 현재 연결 정책·연결 방식·리소스·리전·조건과 MFA·자격 증명 상태는 변경 전에 재확인. 과거 조사 결과를 현재 실효 권한으로 간주하지 않음
- SCP·리소스 정책·세션 정책·명시적 Deny를 함께 검토하고, 콘솔 사용자 권한·EC2 역할·DB SQL 권한을 구분
- 관리·이미지 업로드·Batch 읽기·DB 터널 주체와 세션을 분리하고 기존 ECR·SSM·DB 터널 권한 보존
- 권한 변경 결과는 정책 이름·연결 방식·허용 범위·검증한 동작과 미검증 항목을 Notion 기록에 남기고 정책 원본과 대조. 실제 식별자·인증정보는 기록하지 않음
