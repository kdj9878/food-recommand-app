# AWS 사용자별 권한 현황

사용자·정책 구성 확인일: 2026-10-23 (KST), S3 권한 실검증: 2026-10-24 (KST)

AWS IAM 콘솔의 사용자 목록, Permissions의 연결 방식과 정책 미리보기,
Groups 및 Summary 화면에서 확인한 결과다. 최초 조사 당시 IAM 사용자는 5명이었으며,
사용자의 미사용 계정 정리 요청 후 `AWSMNGUser` 삭제 성공과 현재 사용자 4명을 확인했다.
이후 사용자 승인에 따라 `S3IAMUser`의 개발 버킷 한정 업로드 정책 연결과
`AmazonS3FullAccess` 해제를 완료했다.
실제 계정 번호, 인스턴스 ID, 배포 ID, access key ID는 기록하지 않는다.

## 사용자별 요약

| 사용자 | 담당 용도 | 현재 연결 정책 | 콘솔·MFA | 실제 권한 범위의 특징 |
| --- | --- | --- | --- | --- |
| `AWSMNGUser` | 기존 ECR 초기 구성, 사용 계획 없음 | 사용자 삭제 완료. 아래 정책 상세는 삭제 전 기록 | 삭제 완료 | 현재 사용자 목록에서 제외. 공유 가능한 고객 관리형 정책 자체는 삭제하지 않음 |
| `EC2IAMUser` | EC2 관리·SSM 접속 | AWS 관리형 `AmazonEC2FullAccess` 직접 연결, 인라인 `ec2-ssm-connect-policy`·`ec2-validation-policy` | 활성·MFA 설정 | EC2·ELB·CloudWatch·Auto Scaling 전체 권한과 지정 인스턴스의 SSM 접속. 프로젝트 리소스만으로 제한된 구성은 아님 |
| `RDSIAMUser` | RDS 관리·관측 | AWS 관리형 `AmazonRDSFullAccess`·`AmazonVPCReadOnlyAccess`·`CloudWatchReadOnlyAccess`·`IAMUserChangePassword`, 모두 직접 연결 | 활성·MFA 미설정 | RDS 전체 관리와 관련 확장·관측 동작, VPC 조회, CloudWatch·로그 조회, 자신의 비밀번호 변경. 프로젝트 DB 한 개로 제한되지 않음 |
| `S3IAMUser` | 음식 이미지 업로드·조회 | 개발 스택 `UploadPolicyArn` 직접 연결, 인라인 `RecommendFoodImageUploadCloudShell`·`s3-bucket-access-analyzer-policy` | 활성·MFA 미설정 | 개발 음식 이미지 버킷의 `assets/images/foods/*` 업로드·조회·버전 조회와 해당 경로 목록·버킷 버전 관리 상태 조회 |
| `RecommendFoodAdmin` | 현재 음식 이미지 인프라 관리 | 고객 관리형 `RecommendFoodInfrastructureManagement` 1개, 직접 연결 | 활성·MFA 설정 | 기존 음식 이미지 스택·관련 IAM 정책 버전 관리, 지정 CloudFront 조회, 서울 CloudShell. 프로젝트 전체 인프라 관리 권한은 아직 아님 |

삭제 전 확인한 정책 목록에는 그룹을 통한 연결이 없었다. 기존 사용자 4명은 Groups 화면에서도
그룹 미가입을 확인했다. `RecommendFoodAdmin`은 그룹 없이 전용 정책을 직접 연결해 생성했다.
5명 모두 Permissions boundary가 설정되지 않은 상태로 확인했다.

`root`는 위 IAM 사용자 수에 포함하지 않는 AWS 계정의 루트 사용자다.
이번에는 기존 root 콘솔 세션에서 IAM 화면만 조회했으며 root CloudShell은 사용하지 않았다.
인프라 실행은 `RecommendFoodAdmin`, 이미지 업로드는 `S3IAMUser`로 구분한다.

## 정책별 허용 동작과 제약

### AWSMNGUser (삭제 전 기록)

2026-10-23 사용자가 추가 사용 계획이 없다고 확인하고 정리를 요청했다.
삭제 전 MFA 1개, access key 0개와 ECR 초기 구성 정책 연결을 확인했다.
IAM 콘솔에서 사용자 삭제 성공 메시지와 사용자 수 4명을 확인했다.
`RecommendFoodEcrBootstrap` 고객 관리형 정책 자체의 삭제는 수행하지 않았다.

| 정책 | 허용 동작 | 리소스·조건 |
| --- | --- | --- |
| `RecommendFoodEcrBootstrap` | `cloudshell:CreateEnvironment`, `CreateSession`, `GetEnvironmentStatus`, `StartEnvironment`, `PutCredentials` | `Resource: *`, 정책 자체의 리전 제한 없음 |
| 같은 정책 | `ecr:CreateRepository` | 서울 리전의 `recommend-food-backend`, `recommend-food-batch` 저장소 ARN |
| 같은 정책 | `ecr:DescribeRepositories` | `Resource: *` |

CloudShell을 사용할 수 있다는 사실이 CloudFormation·IAM 관리 권한을 의미하지는 않는다.
정책 JSON은 [AWS IAM 정책 목록](aws-iam-policies.md)의 `RecommendFoodEcrBootstrap` 참고.

### EC2IAMUser

| 정책 | 허용 동작 | 리소스·조건 |
| --- | --- | --- |
| `AmazonEC2FullAccess` | `ec2:*`, `elasticloadbalancing:*`, `cloudwatch:*`, `autoscaling:*` | `Resource: *`, 프로젝트·리전 한정 조건 없음 |
| 같은 정책 | `iam:CreateServiceLinkedRole` | Auto Scaling·EC2 Scheduled·ELB·Spot·Spot Fleet·Transit Gateway 서비스 이름 조건 |
| `ec2-ssm-connect-policy` | `ssm:StartSession` | 지정 서울 EC2 인스턴스와 `SSM-SessionManagerRunShell` 문서 ARN |
| 같은 정책 | `ssmmessages:OpenDataChannel`, `ssm:ResumeSession`, `ssm:TerminateSession` | `arn:aws:ssm:*:*:session/${aws:userid}-*` |
| 같은 정책 | `ssm:DescribeSessions`, `ssm:DescribeInstanceInformation`, `ssm:GetConnectionStatus` | `Resource: *` |
| `ec2-validation-policy` | `access-analyzer:ValidatePolicy` | `arn:aws:access-analyzer:*:*:policy/ec2/*` |

SSM 접속 정책은 접속 대상을 지정하지만 `AmazonEC2FullAccess`의 EC2 전체 권한을
줄이지 않는다. 콘솔 사용자 권한과 서버의 `recommend-food-ec2-role` 권한은 별개다.
세션 문서 ARN과 실제 Session Manager 요청의 일치는 이번 조회에서 실행 검증하지 않았다.

### RDSIAMUser

| 정책 | 주요 허용 범위 | 리소스·조건 |
| --- | --- | --- |
| `AmazonRDSFullAccess` | `rds:*`, 관련 Application Auto Scaling 관리, CloudWatch 경보 생성·삭제 및 조회, 일부 EC2·로그 조회, SNS 발행·조회 | 주요 statement는 `Resource: *` |
| 같은 정책 | `pi:*` | RDS Performance Insights metrics·perf-reports ARN |
| 같은 정책 | `iam:CreateServiceLinkedRole` | RDS·RDS Application Auto Scaling 서비스 이름 조건 |
| 같은 정책 | DevOps Guru insight·anomaly 조회 | 서비스 이름 `RDS` 조건 |
| `AmazonVPCReadOnlyAccess` | VPC·서브넷·보안 그룹·라우팅·네트워크 인터페이스·VPN 등 네트워크 구성 조회 | `Resource: *` |
| `CloudWatchReadOnlyAccess` | CloudWatch·로그 및 관련 관측 서비스 조회, 로그 쿼리와 Live Tail 실행·중지 등 | 대부분 `Resource: *`, 일부 부가 권한은 개별 ARN 제약 |
| `IAMUserChangePassword` | `iam:ChangePassword`, `iam:GetAccountPasswordPolicy` | 비밀번호 변경은 `${aws:username}`에 해당하는 자기 사용자 ARN, 계정 비밀번호 정책 조회는 `*` |

AWS 관리형 정책은 AWS가 갱신할 수 있다. 세부 동작은
[AmazonRDSFullAccess](https://docs.aws.amazon.com/aws-managed-policy/latest/reference/AmazonRDSFullAccess.html)와
[CloudWatchReadOnlyAccess](https://docs.aws.amazon.com/aws-managed-policy/latest/reference/CloudWatchReadOnlyAccess.html)의
현재 기본 버전도 함께 참고한다. RDS 인프라 관리 권한만으로 SQL 사용자 권한이나 실제 DB 접속 가능 여부를 판정하지 않는다.

### S3IAMUser

| 정책 | 허용 동작 | 리소스·조건 |
| --- | --- | --- |
| 개발 스택 `UploadPolicyArn` | `s3:PutObject`, `s3:GetObject`, `s3:GetObjectVersion` | 개발 음식 이미지 버킷의 `assets/images/foods/*` 객체 ARN |
| 같은 정책 | `s3:GetBucketVersioning` | 개발 음식 이미지 버킷 ARN |
| 같은 정책 | `s3:ListBucket`, `s3:ListBucketVersions` | 개발 음식 이미지 버킷 ARN, `s3:prefix = assets/images/foods/*` 조건 |
| `RecommendFoodImageUploadCloudShell` | `cloudshell:CreateEnvironment` | 서울 리전, `cloudshell:VpcIds` 미지정 조건으로 공개 CloudShell 환경 생성 |
| 같은 정책 | `cloudshell:CreateSession`, `GetEnvironmentStatus`, `DescribeEnvironments`, `StartEnvironment`, `PutCredentials`, `GetFileUploadUrls` | 서울 리전, `Resource: *` |
| `s3-bucket-access-analyzer-policy` | `access-analyzer:ValidatePolicy` | `arn:aws:access-analyzer:*:*:policy/s3/*` |

기존 `AmazonS3FullAccess`의 `s3:*`·`s3-object-lambda:*`, `Resource: *`는 해제했다.
현재 연결 정책에는 다른 버킷 접근, 객체 삭제, 버킷 설정 변경과 CloudFront invalidation 권한이 없다.
PutObject 자체는 기존 이미지 교체도 허용하므로 승인 이미지 게시 도구의 조건부 쓰기를 사용한다.
CloudFormation과 CloudFront 조회 권한은 위 정책에 없으며 이전 실제 조회에서
`AccessDenied`를 확인했다. S3 객체 HEAD 성공·없는 키 404는 확인했다.
기존 활성 access key가 최소 1개 있음을 Summary에서 확인했으며 키 값은 문서에 남기지 않았다.
이번 작업에서 기존 키를 변경·폐기하거나 새 키를 발급하지 않았다.

개발 스택의 `UploadPolicyArn` 기본 버전 `v2`를 `S3IAMUser`에 직접 연결했다.
콘솔의 정책 추가·제거 성공 메시지, 최종 연결 정책 3개와 실제 정책 JSON의 버킷·접두사 범위를 확인했다.
2026-10-24 사용자 CloudShell에서 버킷 버전 관리 상태·이미지 62개 목록·HEAD·특정 버전 GET·버전 목록을 재검증했다.
기존 키의 조건부 PUT은 `412`, 요청 전후 버전·해시·크기는 동일했다.
음식 이미지 밖 prefix와 prefix 없는 목록 조회는 각각 `403 AccessDenied`였다.
신규 키 생성, 다른 실제 버킷 요청과 삭제 요청, IAM 시뮬레이터는 실행하지 않았다.
[이미지 업로드 절차](food-image-upload.md)와 [정책 원본](../deploy/food-images-cloudshell-policy.json) 참고.

### RecommendFoodAdmin

| 정책 내 범위 | 허용 동작·대상 |
| --- | --- |
| 템플릿·스택 목록 | 서울 리전 `ListStacks`, `ValidateTemplate`, `GetTemplateSummary` |
| 기존 음식 이미지 스택 | 서울 `recommend-food-images-*` 스택의 조회·템플릿 조회·변경 세트 목록·갱신·갱신 취소·롤백 재개 |
| 변경 세트 | 같은 스택과 `recommend-food-images-*` 변경 세트의 생성·조회·실행·삭제 |
| IAM 정책 조회·버전 관리 | `ListPolicies`는 전체 목록, 나머지는 `recommend-food-images-*` 정책 ARN의 조회·버전 생성·기본 버전 지정·버전 삭제·연결 대상 조회 |
| CloudFront | 지정한 개발 배포의 `GetDistribution`, `GetDistributionConfig` |
| CloudShell | 서울 공개 환경 생성과 세션·상태 조회·시작·임시 자격 증명 전달·파일 업로드 URL 발급 |

정책 원본은 [food-image-infrastructure-management-policy.json](../deploy/food-image-infrastructure-management-policy.json)이다.
S3 객체 데이터 접근, IAM 사용자·역할 생성, 정책 연결, `iam:PassRole`, CloudFront 수정,
스택 삭제는 이 정책에 없다. 자신의 관리 정책은 `recommend-food-images-*` 접두사에
해당하지 않아 이 정책의 버전 변경 대상으로 포함되지 않는다.
다만 음식 이미지용 IAM 정책을 수정하면 그 정책이 연결된 주체의 권한에 영향을 줄 수 있다.

콘솔 로그인·MFA 등록·access key 0개를 확인했다. 새 사용자 CloudShell에서
STS 호출 주체, 개발 스택·템플릿·CloudFront 조회, 변경 세트 생성·실행을 검증했다.
개발 업로드·캐시 무효화 정책 2개 갱신은 `UPDATE_COMPLETE`로 완료했다.
이 결과가 다른 인프라 생성·갱신까지 가능하다는 의미는 아니다.

## 별도 SSO 개발 읽기 접근 (2026-10-24)

IAM 사용자 4명과 별개로 Identity Center 사용자 `ssoBatchDevUser`를 생성하고
`RecommendFoodBatchDevRead` 권한 세트만 할당했다. MFA 기기 1개와 그룹 0개를 확인했다.
기존 `ssoDbAccessUser`에서는 개발 읽기 할당을 해제했고
`RecommendFoodProductionDBTunnel`만 유지된 상태를 재조회했다.
새 권한은 개발 이미지의 `s3:GetObject`와 개발 버킷의 `s3:ListBucket`만 허용하고 세션은 1시간이다.
IAM 사용자 추가나 장기 access key 발급은 하지 않았다.
로컬 프로필은 DB 터널과 별도의 SSO 세션을 사용한다. 새 사용자의 STS 역할·세션 주체와
Batch 실제 HEAD 검사 성공을 확인했다. 생성 역할의 정책 시뮬레이션에서는
GetObject 허용·PutObject 및 DeleteObject 거부를 확인했다.
기존에 발급된 S3 역할 임시 자격 증명은 만료까지 유효할 수 있다.
이는 개발 역할 검증이며 운영 EC2 검증은 아니다.
[로컬 Batch 검증 진행 상태](food-image-local-batch-verification.md)를 참고한다.

## 해석 범위와 갱신 방법

이 문서는 연결된 identity-based policy의 허용 범위를 정리한 시점별 기록이다.
모든 API의 실효 권한을 실행 검증한 결과는 아니다. SCP, 리소스 정책, 세션 정책,
명시적 Deny, 서비스별 제약과 현재 리소스 상태에 따라 실제 요청은 거부될 수 있다.
반대로 리소스 정책 등 다른 경로의 접근은 이번 사용자 정책 목록만으로 모두 파악되지 않는다.
역할 신뢰 정책 전체, root 자격 증명 상태와 기존 사용자 전체의 access key 목록은 이번 조사 범위에 포함하지 않았다.

권한을 바꾸면 다음 항목을 함께 갱신한다.

1. 사용자별 정책 이름·유형·직접/인라인/그룹 연결 방식
2. 허용 동작, 리소스 ARN 패턴과 리전·조건
3. 콘솔·MFA 및 필요한 자격 증명 현황 (식별자·비밀 값 제외)
4. 정책 원본과 [AWS IAM 정책 목록](aws-iam-policies.md)
5. 실제로 실행 검증한 API와 남은 미검증 항목

EC2·RDS 권한 축소와 기존 사용자의 MFA·access key 정리는 수행하지 않았다.
S3 권한은 사용자가 임시 중복 연결을 포함한 교체 순서를 명시적으로 승인한 뒤
개발 스택 `UploadPolicyArn` 연결 → `AmazonS3FullAccess` 해제 순서로 축소했다.
