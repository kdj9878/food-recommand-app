# 로컬 Batch의 개발 S3 검증

2026-10-24 로컬 Batch의 개발 읽기 전용 역할을 구성했다. 최초에는 기존 DB 터널용 SSO 사용자에
별도 역할을 할당했으나, 이후 사용자가 로그인 사용자 자체도 분리하도록 요청했다.
현재 `ssoBatchDevUser`로 개발 읽기 권한 이전을 완료했다.
서버 운영 역할과 기존 DB 터널 권한은 유지한다.

## 준비 상태

| 항목 | 상태 |
| --- | --- |
| 읽기 전용 정책 원본 | `deploy/food-images-batch-dev-sso-policy.json` 작성 |
| 권한 세트 | `ssoBatchDevUser`에만 개발 읽기 할당, 기존 `ssoDbAccessUser`의 S3 할당 해제 완료, 세션 1시간 |
| 새 사용자 | `ssoBatchDevUser` 생성·소유자 비밀번호 설정 완료, MFA 기기 1개·그룹 0개 확인 |
| 로컬 프로필 | `recommend-food-batch-dev-read`를 별도 `recommend-food-batch-dev` SSO 세션으로 분리, DB 터널 세션·credentials 파일 보존 |
| SDK SSO 인증 | Batch runtime에 BOM과 같은 버전의 `sso`·`ssooidc` 모듈 추가 |
| 실제 SDK 검사 | `FoodImageS3LiveTest` 추가, 명시적으로 활성화할 때만 HEAD 실행 |
| 로컬 회귀 검증 | Batch 일반 테스트 176개·Javadoc 성공, 실환경 테스트 1개는 건너뜀 |
| 실환경 검사 | 새 사용자 `ssoBatchDevUser`의 STS 역할·세션 주체 확인 후 실제 HEAD 테스트 1개 성공, 실패·오류·건너뜀 0개 |
| 쓰기·삭제 제한 | 생성 역할의 정책 시뮬레이션에서 개발 이미지 GetObject 허용, PutObject·DeleteObject 암묵적 거부 확인 |

사용자가 root 관리 세션으로 전환한 뒤 기존 SSO 사용자 `ssoDbAccessUser`와 대상 계정을 확인했다.
기존 `RecommendFoodProductionDBTunnel`과 새 권한 세트가 별도로 존재하며,
새 권한 세트에는 inline policy만 있고 AWS·고객 관리형 정책은 각각 0개다.
root 관리 콘솔에서 새 권한 세트 생성 후 사용자의 최종 승인을 받아
`ssoDbAccessUser`에게 새 권한 세트 한 개를 계정 할당했다.
`Successfully configured all assignments`와 기존 DB 터널·새 읽기 권한이 함께 표시되는 것을 확인했다.
로컬에는 기존 설정의 필요한 부분만 최소 변경해 새 프로필을 추가하고 SSO 로그인 요청을 시작했다.
비밀번호·MFA와 장치 승인은 사용자가 직접 완료했다. 새 access key를 만들지 않았다.

같은 날 로컬 STS 호출 주체가 `AWSReservedSSO_RecommendFoodBatchDevRead_*`의
assumed role임을 확인한 후 실제 AWS 테스트를 실행했다. JUnit 결과는 테스트 1개,
실패·오류·건너뜀 각각 0개다. 기존 김치전 이미지 HEAD는 `true`, 없는 검사 키는
S3 `404`를 통해 `false`로 확인됐다. Spring 애플리케이션·DB·Job과 S3 쓰기는 실행하지 않았다.

root 관리 콘솔의 IAM 정책 시뮬레이터에서 Identity Center가 실제로 생성한 역할과
`AwsSSOInlinePolicy` 1개를 선택했다. 동일한 개발 김치전 객체 ARN에 대한 결과는 다음과 같다.

| API | 정책 시뮬레이션 결과 |
| --- | --- |
| `s3:GetObject` | Allowed, 일치하는 Allow statement 1개 |
| `s3:PutObject` | Denied, 일치하는 statement 부재에 따른 Implicit deny |
| `s3:DeleteObject` | Denied, 일치하는 statement 부재에 따른 Implicit deny |

시뮬레이션에는 역할의 identity policy와 선택된 SCP 평가를 사용했고 리소스 기반 정책은
추가하지 않았다. 이 결과를 모든 리소스 정책·실시간 요청 조건의 완전한 검증으로 해석하지 않는다.
쓰기·삭제 요청은 실제 S3에 전송하지 않았다.

## SSO 관리자가 구성할 범위

1. `ssoBatchDevUser`를 별도 생성하고 소유자가 비밀번호·MFA 설정
2. 기존 `RecommendFoodBatchDevRead` 권한 세트만 새 사용자에게 대상 계정 할당
3. 기존 `ssoDbAccessUser`의 `RecommendFoodBatchDevRead` 할당만 해제하고 DB 터널 할당 유지
4. 새 사용자에는 S3 읽기만, 기존 사용자에는 DB 터널만 할당된 상태를 양쪽에서 재조회
5. 별도 로컬 SSO 세션에서 새 사용자로 로그인하고 STS 역할·세션 주체와 실제 Batch HEAD 재검증

새 권한 세트를 만들거나 역할 정책을 복제할 필요는 없다. 기존 inline policy 원본은
[`deploy/food-images-batch-dev-sso-policy.json`](../deploy/food-images-batch-dev-sso-policy.json)이다.
작업 시작 시 만료됐던 관리 콘솔이 복구돼 새 사용자 정보와 그룹 0개를 최종 검토했다.
사용자 제공 이메일로 비밀번호 설정 안내를 발송하는 구성이다. 이메일 주소는 저장소에 기록하지 않는다.
사용자로부터 생성·안내 메일 발송·개발 읽기 권한 이전의 최종 승인을 받아 사용자 생성 성공을 확인했다.
소유자가 비밀번호·MFA 설정을 완료했고 관리 콘솔에서 MFA 기기 1개를 확인했다.
새 사용자에 개발 읽기 권한 세트 하나를 할당한 뒤 기존 사용자의 S3 할당만 해제했다.
성공 알림과 계정 할당 목록을 새로 조회해 새 사용자에는 개발 읽기만,
기존 사용자에는 `RecommendFoodProductionDBTunnel`만 남아 있는 것을 확인했다.
로컬 검증용 포털에는 기존 DB 사용자가 로그인돼 있어 브라우저 포털에서만 로그아웃하고
새 사용자 로그인으로 전환했다. 전체 CLI SSO 로그아웃은 실행하지 않았다.
새 장치 인증을 완료한 뒤 STS에서 개발 읽기 역할과 세션 이름 `ssoBatchDevUser`를 함께 확인했다.
해당 프로필로 실제 Batch SDK 검사를 다시 실행해 기존 김치전 이미지 HEAD 성공과
없는 검사 키의 `404` 처리를 확인했다. JUnit 결과는 테스트 1개, 실패·오류·건너뜀 0개다.

허용 동작은 개발 이미지 접두사의 `s3:GetObject`, 개발 버킷의 `s3:ListBucket` 두 개다.
새 키 업로드·삭제·버킷 설정 변경·운영 버킷 접근 권한은 포함하지 않는다.
ListBucket에 prefix 조건을 붙이지 않는 것은 없는 키의 HEAD가 `404`를 반환하도록 하기 위한 계약이다.
권한 세트의 inline policy 배포 시 역할과 정책은 Identity Center가 관리하므로
생성된 역할의 정책을 IAM 화면에서 직접 수정하지 않는다.
[AWS의 권한 세트 정책 설명](https://docs.aws.amazon.com/singlesignon/latest/userguide/permissionsetcustom.html) 참고.

## 로컬 로그인과 실행

기존 `~/.aws/config`·`~/.aws/credentials`는 보존하고 새 이름의 프로필만 추가한다.
같은 이름의 프로필이 이미 있으면 내용을 비교한 뒤 필요한 키만 변경한다.
DB 터널과 별도의 `recommend-food-batch-dev` SSO session을 사용하며
계정 번호·포털 주소·토큰을 저장소에 기록하지 않는다.

```ini
[profile recommend-food-batch-dev-read]
sso_session = recommend-food-batch-dev
sso_account_id = <AWS_ACCOUNT_ID>
sso_role_name = RecommendFoodBatchDevRead
region = ap-northeast-2

[sso-session recommend-food-batch-dev]
sso_start_url = <EXISTING_SSO_START_URL>
sso_region = ap-northeast-2
sso_registration_scopes = sso:account:access
```

```bash
aws sso login --profile recommend-food-batch-dev-read
aws sts get-caller-identity --profile recommend-food-batch-dev-read --query Arn --output text
```

브라우저에서도 별도 사용자로 로그인했는지 확인하고 기존 DB 사용자 로그인으로 장치를 승인하지 않는다.
호출 주체가 읽기 전용 SSO 역할이고 세션 주체가 새 사용자에 해당하는지 확인한다. DB 터널 역할이나 IAM 업로드 사용자라면
실환경 검사를 진행하지 않는다. CLI 성공만으로 Java 인증 검증을 대신하지 않는다.
Java SDK의 SSO 사용에는 `sso`·`ssooidc` 모듈이 필요하다.
[AWS Java SDK 인증 안내](https://docs.aws.amazon.com/sdk-for-java/latest/developer-guide/credentials-temporary.html) 참고.

`batch/`에서 다음 명령을 실행한다. `.env` 파일이나 서버 설정은 수정하지 않는다.

```bash
AWS_PROFILE=recommend-food-batch-dev-read \
AWS_REGION=ap-northeast-2 \
FOOD_IMAGES_S3_BUCKET='<개발_음식_이미지_버킷>' \
FOOD_IMAGE_S3_LIVE_CHECK=true \
./gradlew test --tests 'com.recommendfood.batch.config.FoodImageS3LiveTest' --rerun-tasks
```

이 테스트는 Spring 애플리케이션·DB·Redis·수집 Job을 시작하지 않는다.
실제 Batch 설정의 SDK 기본 자격 증명 체인과 클라이언트 제한 시간·재시도 설정을 사용한다.
기존 `kimchi-jeon.png`의 HEAD 성공과 없는 `food-image-live-check-missing.png`의
`404` → `false` 계약을 검증한다. 후자의 키가 실제로 존재하면 테스트는 실패한다.
운영 버킷 형식·다른 리전은 요청 전에 거부한다.

쓰기·삭제 거부는 SSO 관리 세션의 정책 시뮬레이션 등 리소스를 변경하지 않는 방식으로
별도 확인한다. 실제 삭제나 테스트 객체 생성으로 검증하지 않는다.
이 테스트의 성공만으로 쓰기 거부·서버 컨테이너 인증·전체 Batch Job 검증 완료로 간주하지 않는다.

## 기존 임시 세션의 만료

사용자 할당을 해제해도 이미 발급된 IAM 역할 임시 자격 증명은 만료까지 유효할 수 있다.
현재 개발 권한 세트의 역할 세션 시간은 1시간이다. 기존 사용자 할당 해제는 관리 콘솔에서
재조회했으며, 기존 임시 자격 증명의 만료나 기존 사용자로의 새 자격 증명 발급 거부를
직접 요청해 검증하지는 않았다. 새 사용자로의 발급·실제 읽기 검증과 구분한다.
DB 터널에 영향을 주는 전체 SSO 로그아웃·사용자 비활성화는 수행하지 않는다.
[AWS의 인증 세션 설명](https://docs.aws.amazon.com/singlesignon/latest/userguide/authconcept.html) 참고.
