# AWS CLI와 CloudShell 사용

이 문서는 음식 추천 서비스의 AWS 리소스를 준비할 때 사용하는 AWS CloudShell과
AWS CLI의 역할을 설명한다. ECR 저장소 생성 같은 AWS 계정 수준의 작업은 AWS
CloudShell에서 수행하고, EC2 내부 작업은 Systems Manager Session Manager에서
수행한다.

## 1. 실행 환경 구분

### AWS CloudShell

초기 ECR 저장소와 IAM 구성을 수행하는 기본 환경이다. AWS Management Console에
로그인한 사용자의 임시 자격 증명이 자동으로 연결되고 AWS CLI v2도 설치되어
있으므로 로컬 access key나 AWS CLI profile을 만들 필요가 없다.

### 로컬 macOS

저장소와 소스 코드를 관리하는 환경이다. 이 프로젝트의 AWS 계정 관리 작업에는
로컬 AWS 자격 증명을 사용하지 않는다. AWS CLI를 설치해도 인증 정보 없이 서울
리전 설정만 유지한다.

### EC2 Session Manager

EC2 instance role의 임시 자격 증명으로 ECR 이미지를 pull하고 배포 스크립트를
실행할 때 사용한다. ECR 저장소 생성 같은 계정 초기 구성은 EC2 역할의 책임에
포함하지 않는다. EC2에 개인 access key를 저장하거나 `aws configure`로 장기
자격 증명을 입력하지 않는다.

## 2. CloudShell용 IAM 사용자 준비

CloudShell에는 root 사용자가 아니라 관리 작업용 IAM 사용자로 접속한다. IAM
사용자에는 Console 접근과 MFA를 설정하고 access key는 발급하지 않는다.

음식 이미지 인프라 관리용 별도 `RecommendFoodAdmin`은 생성·정책 연결을 완료했다.
초기 정책은 기존 음식 이미지 스택·정책 갱신 범위로 제한하며 콘솔·MFA 설정과
로그인 검증도 완료했다. 현재 상태는 [AWS IAM 정책 목록](aws-iam-policies.md)을 확인한다.
`S3IAMUser`는 이미지 업로드·조회 작업용으로 구분한다.

ECR 저장소 두 개를 생성하는 단계에는 다음 고객 관리형 정책을 사용할 수 있다.
`<AWS_ACCOUNT_ID>`를 실제 12자리 AWS 계정 번호로 교체한다.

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

정책 이름은 `RecommendFoodEcrBootstrap`을 사용한다. 이 정책은 ECR 저장소 생성과
조회까지만 허용한다. GitHub OIDC provider, 배포 role과 EC2 instance role은
각 책임에 맞는 별도의 최소 권한 정책을 사용한다. 초기 IAM 구성을 위해 임시로
추가한 bootstrap 권한은 구성이 끝나면 제거한다.
현재 사용 중인 전체 정책은 [AWS IAM 정책 목록](aws-iam-policies.md)에서 관리한다.
각 IAM 사용자의 담당 용도와 연결 권한의 과거 조사 결과는 [Notion AWS 권한 조사 기록](https://app.notion.com/p/41902e5184fb81ab81e6e2b91e65e710)을 참고한다.
실행 전 현재 연결 정책과 호출 주체는 [정책 점검 원칙](aws-iam-policies.md#정책-점검-원칙)에 따라 재확인한다.

## 3. CloudShell 열기

1. 관리 작업용 IAM 사용자로 AWS Management Console에 로그인
2. Console 오른쪽 위 리전을 `아시아 태평양(서울)`로 변경
3. 리전 코드가 `ap-northeast-2`인지 확인
4. Console 상단의 terminal 모양 CloudShell 아이콘 선택
5. CloudShell terminal이 준비될 때까지 대기

CloudShell에서 `aws configure`를 실행하거나 access key를 입력하지 않는다.

## 4. 로그인 주체와 리전 확인

```bash
aws --version

aws sts get-caller-identity \
  --query '{Account:Account,Arn:Arn}' \
  --output table
```

다음 조건을 확인한다.

- `Account`가 배포 대상 AWS 계정의 12자리 ID와 일치
- `Arn`이 관리 작업용 IAM 사용자를 가리킴
- `Arn`에 `root`가 포함되지 않음

잘못된 계정이나 사용자가 표시되면 리소스를 생성하지 않고 Console 로그인부터
바로잡는다.

서울 리전을 현재 CloudShell session에 지정한다.

```bash
export AWS_REGION=ap-northeast-2
export AWS_DEFAULT_REGION=ap-northeast-2
echo "$AWS_REGION"
```

정상 결과는 `ap-northeast-2`다.

## 5. ECR 저장소 조회와 생성

기존 저장소를 조회한다.

```bash
aws ecr describe-repositories \
  --region ap-northeast-2 \
  --query 'repositories[].repositoryName' \
  --output table
```

빈 목록이 반환되면 조회 권한은 정상이며 아직 저장소가 없는 상태다.

Backend 저장소를 생성한다.

```bash
aws ecr create-repository \
  --region ap-northeast-2 \
  --repository-name recommend-food-backend \
  --image-scanning-configuration scanOnPush=true \
  --image-tag-mutability IMMUTABLE
```

Batch 저장소를 생성한다.

```bash
aws ecr create-repository \
  --region ap-northeast-2 \
  --repository-name recommend-food-batch \
  --image-scanning-configuration scanOnPush=true \
  --image-tag-mutability IMMUTABLE
```

생성 결과를 확인한다.

```bash
aws ecr describe-repositories \
  --region ap-northeast-2 \
  --repository-names recommend-food-backend recommend-food-batch \
  --query 'repositories[].{Name:repositoryName,URI:repositoryUri,TagPolicy:imageTagMutability}' \
  --output table
```

두 저장소가 표시되고 `TagPolicy`가 모두 `IMMUTABLE`이면 생성이 완료된 것이다.

## 6. 로컬 macOS AWS 설정 정리

CloudShell을 사용하므로 로컬 Mac에는 AWS access key가 필요하지 않다.

```bash
aws configure list
```

정상적인 로컬 상태는 다음과 같다.

```text
profile       <not set>
access_key    <not set>
secret_key    <not set>
region        ap-northeast-2
```

오래된 access key가 `shared-credentials-file`에서 발견되면 먼저 백업한다.

```bash
cp ~/.aws/credentials ~/.aws/credentials.backup
vim ~/.aws/credentials
```

사용하지 않는 `[default]` 구역의 `aws_access_key_id`,
`aws_secret_access_key`와 `aws_session_token`을 삭제하고 `:wq`로 저장한다.

환경변수에 자격 증명이 남아 있는지는 실제 값을 출력하지 않고 이름만 확인한다.

```bash
env | sed -n 's/^\(AWS_[A-Z0-9_]*\)=.*/\1 is set/p'
```

설정되어 있다면 현재 terminal에서 제거한다.

```bash
unset AWS_ACCESS_KEY_ID
unset AWS_SECRET_ACCESS_KEY
unset AWS_SESSION_TOKEN
unset AWS_SECURITY_TOKEN
unset AWS_PROFILE
```

로컬 자격 증명을 제거한 후 로컬에서 `aws sts get-caller-identity`가 자격 증명
오류를 반환하는 것은 정상이다. AWS 계정 작업은 CloudShell에서 실행한다.

## 7. EC2에서 AWS CLI 확인

Session Manager로 EC2에 접속한 뒤 설치와 instance role을 확인한다.

```bash
aws --version
aws sts get-caller-identity
```

AWS CLI가 없다면 Amazon Linux 2023에서 설치한다.

```bash
sudo dnf install -y awscli-2
```

`get-caller-identity`의 ARN은 개인 IAM 사용자가 아니라 EC2 instance profile에
연결된 role을 가리켜야 한다. EC2에서는 개인 access key나 로컬 profile을
사용하지 않는다.

ECR 인증 권한을 확인한다. login password 자체를 화면에 출력하지 않는다.

```bash
aws ecr get-login-password --region ap-northeast-2 \
  | docker login \
      --username AWS \
      --password-stdin <AWS_ACCOUNT_ID>.dkr.ecr.ap-northeast-2.amazonaws.com
```

권한이 정상이라면 `Login Succeeded`가 출력된다.

## 8. 자주 발생하는 오류

### `Unable to locate credentials`

- 로컬 Mac: CloudShell 사용 방침에서는 정상 상태
- CloudShell: Console session 만료 여부를 확인하고 CloudShell 재시작
- EC2: instance profile 연결과 Instance Metadata Service 접근 확인

### `AccessDenied` 또는 `AccessDeniedException`

CloudShell에서 요청 주체를 확인한다.

```bash
aws sts get-caller-identity \
  --query '{Account:Account,Arn:Arn}' \
  --output table
```

의도한 계정과 IAM 사용자가 맞다면 오류 메시지의 action과 resource ARN을
기준으로 정책을 검토한다. `AdministratorAccess`나 `Resource: "*"`를
불필요하게 추가하지 않는다.

### `You must specify a region`

명령에 `--region ap-northeast-2`를 추가한다.

### ECR 저장소가 이미 존재함

`RepositoryAlreadyExistsException`이 발생하면 생성 명령을 반복하지 않고 조회로
현재 설정을 확인한다.

## 9. 공식 참고 문서

- [AWS CloudShell 소개](https://docs.aws.amazon.com/cloudshell/latest/userguide/welcome.html)
- [AWS CloudShell IAM 권한](https://docs.aws.amazon.com/cloudshell/latest/userguide/sec-auth-with-identities.html)
- [AWS CloudShell 리전과 환경](https://docs.aws.amazon.com/cloudshell/latest/userguide/working-with-aws-cloudshell.html)
- [AWS CLI v2 설치 또는 업데이트](https://docs.aws.amazon.com/cli/latest/userguide/getting-started-install.html)
- [AWS CLI 인증과 자격 증명 방식](https://docs.aws.amazon.com/cli/latest/userguide/cli-chap-authentication.html)
- [Amazon ECR IAM 정책 예시](https://docs.aws.amazon.com/AmazonECR/latest/userguide/security_iam_id-based-policy-examples.html)
