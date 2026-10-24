# 음식 이미지 S3·CloudFront 인프라 구성

이전 작업의 3단계 실행 절차다. [저장·제공 설계](food-image-storage-design.md)와
[이전 전 점검](food-image-migration-audit.md)을 기준으로 한다.
2026-10-22 개발 스택의 리소스 8개 생성을 완료했다. 운영 스택과 IAM 역할 연결은 아직 수행하지 않았다.

2026-10-22 AWS 콘솔의 서울 CloudShell에 접속했으나 현재 로그인 주체의
`cloudformation:ListStacks`와 대상 개발 스택의 `cloudformation:DescribeStacks`가
모두 `AccessDenied`로 거부돼 최초 시도를 중단했다.

같은 날 사용자가 **이번 개발 스택 생성에 한해서 root 사용 예외**를 명시적으로 승인했다.
예외 범위는 템플릿의 개발 리소스 8개 생성이며 운영 스택 생성과 IAM 역할 연결은 포함하지 않는다.
일반 운영의 IAM 사용자·역할 사용 원칙은 유지한다.

개발 생성에서는 업로드 파일의 SHA-256이 로컬 템플릿과 같은지 확인하고,
AWS `validate-template` 통과 및 변경 세트의 8개 `Add`를 검토한 뒤 실행했다.
스택의 `CREATE_COMPLETE`를 확인했다. 실제 버킷명·배포 ID·도메인·정책 ARN은
해당 스택의 Outputs에서 조회하며 저장소에는 고정하지 않는다.

## 개발 스택 검증 결과

2026-10-22 AWS API와 실제 HTTP 응답으로 확인한 결과다.

| 항목 | 결과 |
| --- | --- |
| 스택과 리소스 | 스택 `CREATE_COMPLETE`, 리소스 8개 모두 `CREATE_COMPLETE` |
| CloudFront 전파 | `Deployed` |
| S3 퍼블릭 차단 | 4개 설정 모두 활성화 |
| 소유권·암호화·버전 | BucketOwnerEnforced, SSE-S3 AES256, Enabled |
| 원본 접근 | OAC always·SigV4, Origin Path 비움 |
| 버킷 정책 | 해당 배포 ARN만 이미지 접두사 읽기 허용, HTTP 거부 |
| 캐시 | TTL 0/86400/86400초, 쿠키·헤더·쿼리 제외, 오류 캐시 10초 |
| 메서드·HTTPS | GET/HEAD만 허용, HTTP 이미지 경로 요청은 301 |
| IAM 정책 | 3개 모두 사용자·그룹·역할 연결 0건 |
| 업로드 상태 | 버킷 객체 0개 |
| 익명 S3 경로 요청 | 403 |
| CloudFront HTTPS 이미지 경로 요청 | 이미지 미업로드 상태에서 403 |

위 403은 실제 이미지 전달 성공을 의미하지 않는다. 이미지가 있는 상태에서의 CloudFront 200,
S3 직접 접근 차단, 원본과 다운로드 파일의 해시 일치는 4단계 업로드 때 확인한다.
Batch 역할의 HeadObject 성공·누락 404와 업로드 역할의 동작도 역할 연결 이후 검증해야 한다.
운영 스택 생성, 역할 연결, 이미지 업로드와 Backend URL 전환은 이번 root 예외 범위에서 수행하지 않았다.

이후 같은 날 별도 사용자 승인을 받아 업로드 작업용 IAM 사용자에 CloudShell 정책을 추가하고,
IAM 사용자로 개발 이미지 62개를 업로드했다. S3 체크섬과 CloudFront 다운로드 해시를 모두 검증했으며,
실제 이미지 경로에서 익명 S3 403·CloudFront HTTPS 200·HTTP 301을 확인했다.
상세 결과는 [개발 음식 이미지 업로드](food-image-upload.md)를 따른다.

## 구성 대상

소스는 [`deploy/food-images-stack.json`](../deploy/food-images-stack.json)이다.
2026-10-24 결정으로 기존 스택의 버킷·CloudFront를 개발·운영 공용으로 사용한다.
환경마다 새 스택을 만들지 않고 실행 주체별 권한을 분리한다.

| 리소스 | 설정 |
| --- | --- |
| S3 | 서울 리전, 비공개, 모든 퍼블릭 접근 차단, ACL 비활성화 |
| 데이터 보호 | SSE-S3 암호화, 버전 관리, 버킷 삭제·교체 시 Retain |
| CloudFront | 기본 HTTPS 도메인, S3 REST 원본, OAC `always`·SigV4 서명 |
| 버킷 정책 | 해당 배포의 이미지 접두사 읽기 허용, HTTP 접근 명시적 거부 |
| 전송·캐시 | GET/HEAD, HTTPS 리다이렉트, TTL 0/86400/86400초, 403·404 오류 캐시 10초 |
| 캐시 키 | 쿠키·요청 헤더·쿼리 문자열 제외 |
| IAM | Batch 읽기, 업로드, 캐시 무효화 정책을 각각 생성. 역할 자동 연결 없음 |

CloudFront 가격 클래스는 `PriceClass_All`로 전 세계 엣지를 허용한다.
사용량에 따라 저장·요청·전송·버전 보관·캐시 무효화 비용이 발생하며 템플릿은 정액 요금제 계약을 추가하지 않는다.
Web CORS와 사용자 지정 도메인은 최초 구성에 포함하지 않는다.
객체의 `Content-Type`과 `Cache-Control`은 4단계 업로드 때 설정해야 하며 이 템플릿이 자동으로 붙이지 않는다.

## 실행 환경과 권한

[AWS CLI 운영 절차](aws-cli-setup.md)에 따라 서울 리전의 AWS CloudShell에서 실행한다.
로컬 AWS 자격 증명이나 EC2 역할에 계정 관리 권한을 추가하지 않는다.
템플릿에는 인증정보와 실제 운영 식별자가 없으며 CloudFormation이 계정·리전 참조를 해석한다.

기존 `RecommendFoodEcrBootstrap`은 ECR 용도라 이 스택을 생성할 수 없다.
CloudShell 로그인 주체 또는 관리자가 지정한 CloudFormation 실행 역할에 다음 작업 권한이 필요하다.

- CloudFormation 템플릿 검증, 변경 세트 생성·조회·실행, 스택 조회
- 대상 이미지 버킷 생성과 퍼블릭 차단·소유권·암호화·버전 관리·정책·태그 구성
- 해당 OAC·캐시 정책·배포의 생성·조회·업데이트와 롤백에 필요한 정리
- 템플릿의 관리형 IAM 정책 생성·조회·버전 관리·태그·롤백 정리

기존 배포 역할에 임의로 관리자 권한을 추가하지 않는다.
`CAPABILITY_IAM`은 IAM 리소스 생성 동의이며 실행 주체에게 부족한 권한을 부여하지 않는다.
역할에 정책을 연결하는 권한은 별도이며, 생성 단계에서는 연결하지 않는다.

## 개발 스택 생성

CloudShell의 `Actions → Upload file`에서 `food-images-stack.json`을 업로드한다.
이미 같은 이름의 파일이 있다면 업로드 전에 다른 작업의 파일인지 확인하고 보존한다.
아래 명령은 파일이 현재 디렉터리에 있는 경우를 기준으로 한다.

```bash
export AWS_REGION=ap-northeast-2
export AWS_DEFAULT_REGION=ap-northeast-2
export FOOD_IMAGE_ENV=dev
export FOOD_IMAGE_STACK="recommend-food-images-${FOOD_IMAGE_ENV}"
export FOOD_IMAGE_BUCKET_SUFFIX='foodimg01'
```

마지막 값은 예시다. 처음 생성하기 전에 직접 정한 소문자 영문·숫자 3~12자로 교체할 수 있다.
접미사는 생성 후 변경하지 않는다. 변경하면 버킷 교체 대상이 되며 기존 파일은 자동 복사되지 않는다.
버킷명은 `recommend-food-food-images-{환경}-{접미사}-{계정 ID}`다.
기존 이름이 사용 중이면 새 스택의 첫 생성 전에 다른 접미사를 정한다.

로그인 계정과 역할이 대상 환경인지 CloudShell 안에서 확인하고 결과를 저장소에 기록하지 않는다.

```bash
aws sts get-caller-identity
```

템플릿을 검증한다.

```bash
aws cloudformation validate-template \
  --region "$AWS_REGION" \
  --template-body file://food-images-stack.json
```

먼저 실행하지 않는 변경 세트를 만든다.

```bash
aws cloudformation deploy \
  --region "$AWS_REGION" \
  --stack-name "$FOOD_IMAGE_STACK" \
  --template-file food-images-stack.json \
  --parameter-overrides \
    Environment="$FOOD_IMAGE_ENV" \
    BucketSuffix="$FOOD_IMAGE_BUCKET_SUFFIX" \
  --capabilities CAPABILITY_IAM \
  --no-execute-changeset
```

출력된 변경 세트 ARN을 `FOOD_IMAGE_CHANGE_SET`에 지정한다.

```bash
export FOOD_IMAGE_CHANGE_SET='<변경_세트_ARN>'

aws cloudformation describe-change-set \
  --region "$AWS_REGION" \
  --change-set-name "$FOOD_IMAGE_CHANGE_SET" \
  --query '{Status:Status,ExecutionStatus:ExecutionStatus,Changes:Changes[].ResourceChange.{Action:Action,Type:ResourceType,Replacement:Replacement}}'
```

첫 생성은 S3 버킷·버킷 정책, OAC, 캐시 정책, CloudFront 배포, IAM 정책 3개로 총 8개 리소스 추가다.
기존 리소스의 제거·교체가 보이면 실행하지 않고 파라미터와 스택을 다시 확인한다.
변경 내용을 확인한 뒤 실행한다.

```bash
aws cloudformation execute-change-set \
  --region "$AWS_REGION" \
  --change-set-name "$FOOD_IMAGE_CHANGE_SET"

aws cloudformation wait stack-create-complete \
  --region "$AWS_REGION" \
  --stack-name "$FOOD_IMAGE_STACK"
```

첫 생성이 아닌 변경에는 `stack-update-complete` waiter를 사용한다.
생성이 실패하면 스택 이벤트에서 원인을 확인하고, Retain으로 남은 버킷이 있는지도 확인한다.
기존 버킷을 삭제하거나 비우는 방식으로 자동 복구하지 않는다.

```bash
aws cloudformation describe-stack-events \
  --region "$AWS_REGION" \
  --stack-name "$FOOD_IMAGE_STACK"

aws cloudformation describe-stacks \
  --region "$AWS_REGION" \
  --stack-name "$FOOD_IMAGE_STACK" \
  --query 'Stacks[0].Outputs'
```

## 생성 후 확인과 역할 연결

출력값은 환경별 운영 설정에만 보관한다. 아직 Backend·Batch의 `.env`에 적용하지 않는다.

| 출력 | 후속 사용 |
| --- | --- |
| `BucketName` | 업로드 대상과 Batch `FOOD_IMAGES_S3_BUCKET` |
| `DistributionId` | 승인된 이미지 교체의 invalidation 대상 |
| `FoodImagesBaseUrl` | Backend `FOOD_IMAGES_BASE_URL` |
| `BatchReadPolicyArn` | 해당 환경 Batch 실행 역할에 연결할 정책 |
| `UploadPolicyArn` | 승인된 업로드 작업의 역할에 연결할 정책 |
| `InvalidationPolicyArn` | 승인된 이미지 교체 작업의 역할에만 추가 연결 |

관리자가 대상 역할과 환경을 확인한 뒤 필요한 정책만 연결한다.
운영 Batch가 현재 EC2 역할을 사용하면 그 역할의 기존 ECR·SSM 정책을 유지하고 읽기 정책만 추가한다.
동일 EC2의 컨테이너별 IAM 격리가 보장되는 것은 아니므로 Backend에 S3 권한이 전혀 없다고 간주하지 않는다.

2026-10-24 최초 점검에서 운영 EC2 상세·보안 탭과 IAM 역할 화면을 읽기 전용으로 확인했다.
연결 역할은 `recommend-food-ec2-role`이며 권한 정책은 `AmazonSSMManagedInstanceCore`,
`RecommendFoodEcrPull` 두 개다. 음식 이미지 읽기 정책은 아직 연결되지 않았다.
운영 서버의 환경변수 파일·실행 중인 컨테이너도 SSM 세션에서 읽기 전용으로 확인했다.
실제 값이나 다른 비밀 값을 출력하지 않고 필요한 키의 존재·일치 여부만 집계했다.

| 검사 | 결과 |
| --- | --- |
| `backend.env`, `batch.env` | 모두 존재, 파일 권한 각각 `600` |
| Backend `FOOD_IMAGES_BASE_URL` | 파일·실행 컨테이너 모두 미설정 |
| Batch `FOOD_IMAGE_STORAGE_TYPE` | 파일·실행 컨테이너 모두 미설정 |
| Batch `FOOD_IMAGES_S3_BUCKET` | 파일·실행 컨테이너 모두 미설정 |
| Batch `AWS_REGION` | 파일·실행 컨테이너 모두 미설정 |
| 실행 중인 Backend·Batch | 각각 1개 |
| 컨테이너 환경변수의 고정 AWS access key·secret key·session token | 두 컨테이너 모두 없음 |

같은 날 사용자 최종 승인 후 root 관리 콘솔에서 공용 스택의 `BatchReadPolicyArn` 정책을
`recommend-food-ec2-role`에 연결했다. 성공 알림과 정책 총 3개를 확인했으며 기존 SSM·ECR 정책은 유지됐다.
실제 읽기 정책은 공용 버킷 `assets/images/foods/*`의 `s3:GetObject`와 해당 버킷 전체의
`s3:ListBucket`만 포함한다. 업로드·삭제·캐시 무효화 정책은 연결하지 않았다.

SSM에서 `backend.env`에 공용 `FOOD_IMAGES_BASE_URL` 1개, `batch.env`에
`FOOD_IMAGE_STORAGE_TYPE=s3`, 공용 `FOOD_IMAGES_S3_BUCKET`, `AWS_REGION=ap-northeast-2`를 추가했다.
기존 두 파일의 바이트가 접두사로 그대로 보존되고 파일 권한이 `600`임을 확인했으며,
추가 항목을 다시 읽어 값 일치·각 키 1개를 검증했다. 실제 식별자와 비밀 값은 문서에 기록하지 않는다.

실행 중인 Batch의 네트워크 네임스페이스에서 호스트 AWS CLI를 실행해
`recommend-food-ec2-role`의 임시 자격 증명 사용과 김치전 WebP의 S3 HEAD 성공을 확인했다.
검사 프로세스는 고정 AWS 환경변수를 제거하고 로컬 config·credentials 파일을 사용하지 않았다.
응답은 `image/webp`, 212,362바이트로 게시 manifest와 일치했다.
이는 네트워크·역할 접근 검사이며 새 Batch Java SDK의 운영 기동 검증을 대신하지 않는다.
없는 키의 404와 새 애플리케이션 실제 동작은 배포 후 검증 대상이다.

컨테이너 재기동·배포·Batch Job 실행은 수행하지 않았으므로 실행 컨테이너의 이미지 설정은 아직 이전 상태다.
추가한 env는 다음 컨테이너 재생성 시 적용된다. 점검용 SSM 세션은 종료했다.

개발 역할에 운영 정책을 연결하지 않고 업로드·invalidation 정책을 Batch 역할에 연결하지 않는다.
업로드 권한은 승인 여부를 판별하지 못하므로 실제 덮어쓰기 방지는 후속 업로드 도구에서 구현한다.

2026-10-23 승인 이미지 게시 도구 구현에 맞춰 로컬 템플릿의 업로드 정책에 버킷 한정
`s3:GetBucketVersioning`, invalidation 정책에 배포 한정 `cloudfront:GetDistribution`을 추가했다.
같은 날 `RecommendFoodAdmin`으로 변경 세트를 검토·실행해 개발 스택 `UPDATE_COMPLETE`를 확인했다.
변경은 위 IAM 정책 2개 수정뿐이며 교체는 없었다. 두 정책의 기본 버전은 `v2`다.
갱신 직후에는 모두 미연결이었고, 이후 업로드 정책만 `S3IAMUser`에 연결해 전체 S3 권한을 대체했다.
적용한 템플릿의 정규화 JSON SHA-256은 저장소 템플릿과 일치했다. 실제 역할 연결은 대상과 환경 검토 후 별도 수행한다.
교체·복구 버전 기록과 조건부 쓰기는 [승인 이미지 S3 게시](food-image-publication.md)를 따른다.

인프라 완료 기준:

- 스택 `CREATE_COMPLETE`와 CloudFront 배포 `Deployed` 확인
- S3 퍼블릭 차단 4개·소유권·암호화·버전 관리와 배포 한정 버킷 정책 확인
- 연결할 역할별 정책 범위와 실제 연결 상태 확인
- 업로드 도구용 역할로 이미지 접두사에 업로드·조회 가능 여부 검증
- Batch 역할에서 기존 키의 HeadObject 성공, 없는 키의 404 확인
- 익명 S3 직접 접근 차단, CloudFront HTTPS 이미지 200과 HTTP 리다이렉트 확인
- 이미지 접두사 밖의 객체가 CloudFront로 제공되지 않는지 확인

아직 버킷이 비어 있으므로 이미지 200 검증은 4단계의 첫 이미지 업로드와 함께 완료한다.
권한 부족의 403을 이미지 누락으로 판정하지 않는다.
Web 지원 시 CORS도 실제 허용 origin에서 별도 검증한다.

## 운영 스택과 다음 단계

개발 검증 후 `FOOD_IMAGE_ENV=prod`, `FOOD_IMAGE_STACK=recommend-food-images-prod`로 바꾸고
운영 계정·역할을 확인한 뒤 기존 공용 버킷·배포 Outputs를 참조하고 필요한 읽기 정책만 연결한다.
새 운영 버킷·배포 생성은 필요하지 않다. [공용 WebP 제공 계약](food-image-optimization.md)을 따른다.
이후 4단계에서 이전 목록의 SHA-256이 현재 파일과 같은지 확인하고 PNG를 업로드한다.
개발 환경 업로드 도구와 권한·검증 절차는 [개발 음식 이미지 업로드](food-image-upload.md)를 따른다.
Backend URL 전환은 애플리케이션 구현과 운영 이미지 검증 이후에 진행한다.

## 검증 범위

로컬에서는 JSON 구문과 `cfn-lint`의 리소스·속성·참조 검증을 수행한다.
2026-10-22 `cfn-lint 1.58.0`의 서울 리전 검증과 로컬 정책 범위·문서 링크 검사를 통과했다.
AWS의 실제 권한, 이름 충돌, 서비스 한도, OAC 응답과 네트워크 동작은 로컬 검사로 검증할 수 없다.
AWS `validate-template`, 변경 세트 검토와 위 생성 후 확인이 끝나야 3단계 완료로 기록한다.

참고: [CloudFormation S3 버킷](https://docs.aws.amazon.com/AWSCloudFormation/latest/TemplateReference/aws-resource-s3-bucket.html),
[CloudFormation OAC](https://docs.aws.amazon.com/AWSCloudFormation/latest/TemplateReference/aws-resource-cloudfront-originaccesscontrol.html),
[S3 원본 접근 제한](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/private-content-restricting-access-to-s3.html).
