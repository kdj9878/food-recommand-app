# 개발 음식 이미지 업로드

2026-10-24 이후 개발·운영은 같은 버킷·CloudFront를 참조하며 새 게시 대상은 WebP다.
아래 PNG 전체 이전은 과거 실행 기록이다. [최신 경량화·게시 절차](food-image-optimization.md)를 따른다.

S3 이전 4단계의 개발 환경 실행 절차다.
[인프라 구성](food-image-infrastructure.md)의 개발 스택과
[이전 전 점검](food-image-migration-audit.md)의 목록을 사용한다.
2026-10-22 IAM 사용자로 개발 이미지 62개 업로드와 S3·CloudFront 검증을 완료했다.

이후 생성·승인된 단일 신규 이미지와 재생성 교체는 [승인 이미지 S3 게시](food-image-publication.md)를 따른다.
아래 기존 도구의 기본 동작은 계속 신규 키만 조건부 생성하며 기존 키를 교체하지 않는다.

## 개발 업로드 결과

| 항목 | 결과 |
| --- | --- |
| 업로드 주체 | 승인된 업로드 작업용 IAM 사용자. root로 이미지 업로드하지 않음 |
| 전달 묶음 | 로컬과 CloudShell의 SHA-256 일치, 파일 64개 확인 |
| 원본 | CloudShell dry-run에서 이미지 62개·159,155,761바이트 검증 |
| 신규 업로드 | 62개 |
| 기존 객체 재사용 | 0개 |
| 목록 외 원격 키 | 0개 |
| S3 검증 | 62개 모두 HeadObject SHA-256·크기·Content-Type·Cache-Control·암호화 일치 |
| CloudFront 검증 | 62개 모두 서명 없는 GET 200·전체 다운로드 크기·SHA-256 일치 |
| 최종 S3 목록 | 목록의 키 62개와 정확히 일치, 총 159,155,761바이트 |
| 대표 이미지 접근 | 김치전: 익명 S3 HEAD 403, CloudFront HTTPS HEAD 200, HTTP HEAD 301 |
| 실행 결과 | 업로드 도구와 원격 실행 래퍼의 종료 코드 모두 0 |

완료 요약은 Git 제외 산출물 `upload-result.json`에도 기록한다.
이번 실행에서는 운영 버킷·DB와 Backend URL을 변경하지 않았다.
개발 스택의 Batch 읽기·업로드·invalidation 관리형 정책은 여전히 미연결 상태다.
업로드 작업은 기존 S3 권한과 새 CloudShell inline 정책으로 수행했다.

## 실행 계약

- `scripts/upload_food_images.py`는 기본적으로 AWS 요청 없는 dry-run
- 실제 업로드는 `--apply`, 개발 버킷, CloudFront 기본 HTTPS origin을 모두 명시할 때만 실행
- 같은 계정의 IAM 사용자·역할만 허용, root와 운영 버킷은 거부
- 전체 목록의 경로·중복·승인 값·원본 파일 크기·SHA-256을 먼저 검사
- 원본을 임시 사본으로 고정하고 다시 해시를 검사한 뒤 업로드
- `PutObject`의 `If-None-Match: *`로 기존 키 덮어쓰기 방지
- 기존 객체가 해시·크기·메타데이터까지 같으면 재사용, 다르면 쓰기 전에 중단
- 동시 생성으로 412가 발생하면 해당 객체를 다시 검증, 다른 내용은 중단
- 삭제·원격 정리·기존 이미지 교체·invalidation은 수행하지 않음
- 모든 객체에 `image/png`, `public, max-age=300, s-maxage=86400`, SSE-S3와 SHA-256 체크섬 지정
- 업로드 후 S3 HeadObject 체크섬과 CloudFront 전체 GET 다운로드의 크기·SHA-256 확인

`HeadObject` 사전 조회로 누락을 판단하지 않는다. 업로드 정책의 접두사 제한에 맞춰
`ListObjectsV2 --prefix assets/images/foods/`로 기존 키를 조회한다.
이렇게 하면 제한된 목록 권한 때문에 없는 키의 HeadObject가 403을 반환하는 경우를 누락으로 오인하지 않는다.
목록 외 기존 원격 키는 삭제하지 않고 완료 요약의 `unlistedRemoteKeys` 개수로 보고한다.

## 업로드 주체의 권한

개발 스택의 `UploadPolicyArn`만 승인된 업로드 작업용 IAM 사용자·역할에 연결한다.
이 정책은 개발 이미지 접두사의 `PutObject`, `GetObject`, `GetObjectVersion`과
접두사로 제한된 버킷 목록·버전 목록 권한이다. 다른 버킷과 객체 삭제 권한은 포함하지 않는다.
단, IAM의 PutObject 권한 자체가 기존 객체 덮어쓰기를 막는 것은 아니므로 이 도구의 조건부 요청을 사용한다.

이미 해당 권한이 준비된 IAM 주체라면 추가 권한 없이 진행한다.
권한 연결은 실제 대상 주체와 정책을 확인하고 승인받은 후에만 수행한다.
앞선 root 예외는 개발 스택 생성까지였으므로 권한 연결·업로드로 자동 확장하지 않는다.
CloudShell 사용 권한도 필요하며 로컬 access key를 생성하지 않는다.
업로드에는 CloudFormation 관리·Batch 읽기·invalidation 권한이 필요하지 않다.

최초 업로드 당시 IAM 사용자에는 기존 `AmazonS3FullAccess`와 별도 접근 분석 정책이 연결돼 있었다.
2026-10-23 사용자 승인 후 `S3IAMUser`에 개발 스택 `UploadPolicyArn`의 `v2`를 연결하고
`AmazonS3FullAccess`를 해제했다. 실제 연결 정책 3개와 버킷·접두사 제약을 콘솔에서 확인했다.
현재는 개발 이미지 경로의 업로드·조회·버전 조회, 경로 목록과 버킷 버전 관리 상태 조회만 S3 정책에 포함한다.
CloudShell·접근 분석 인라인 정책은 유지했다. 기존 access key와 MFA 설정은 변경하지 않았다.
축소 후 2026-10-24 실제 S3 요청 검증 결과는 아래와 같다.
CloudShell 오류 상세에서 `cloudshell:CreateEnvironment`에 대한 `AccessDenied`를 확인했다.
2026-10-22 사용자가 기존 root 관리 세션에서 이 IAM 사용자에게 CloudShell 정책을 별도 추가하고
IAM 사용자로 이미지 62개 업로드를 진행하도록 명시적으로 승인했다.
승인된 정책으로
[`deploy/food-images-cloudshell-policy.json`](../deploy/food-images-cloudshell-policy.json)을 사용한다.
이 정책은 서울 리전의 공개 CloudShell 환경 생성, 세션·상태·환경 조회, 시작,
현재 Console 임시 자격 증명 전달과 CloudShell 파일 업로드 URL 발급에 한정한다.
VPC 환경 생성·파일 다운로드 URL 발급·환경 삭제·IAM 관리·S3 접근 권한은 추가하지 않는다.
`CreateEnvironment`는 AWS가 리소스 `*`를 요구하며, 리전과 VPC 조건으로 범위를 제한한다.
별도 inline 정책 `RecommendFoodImageUploadCloudShell`을 추가한 뒤 재조회해 로컬 검토안과 같은지 검증했다.
기존 S3 정책은 수정하지 않았다. 같은 이름의 정책이 있으면 먼저 비교하고 임의로 덮어쓰지 않는 조건으로 실행했다.
CloudShell 권한은 기존 Console 자격 증명을 셸에서도 사용할 수 있게 하므로,
S3 정책과 별도로 실제 연결 직전 확인이 필요하다.

## 권한 축소 후 실검증 (2026-10-24)

서울 CloudShell의 STS 호출 주체가 `S3IAMUser`임을 확인하고 개발 버킷에서 실행했다.
새 access key를 발급하거나 IAM 정책을 변경하지 않았다.

| 검증 | 실제 결과 |
| --- | --- |
| `GetBucketVersioning` | `Enabled` |
| `ListObjectsV2`, prefix `assets/images/foods/` | 62개, `IsTruncated=false` |
| 김치전 `HeadObject`, 체크섬 포함 | `image/png`, 2,462,704바이트, SHA-256 조회 성공 |
| 현재 VersionId를 지정한 `GetObject` | 다운로드 SHA-256이 HEAD 체크섬과 일치 |
| 같은 키·같은 내용의 `PutObject`, `If-None-Match: *` | `412 PreconditionFailed`, 기존 키 보호 |
| 조건부 요청 전후 원본 대조 | VersionId·SHA-256·크기 동일, 해당 키의 버전 목록 1개 |
| `ListObjectVersions`, 해당 이미지 키 prefix | 조회 성공 |
| `ListObjectsV2`, prefix `assets/images/not-foods/` | `403 AccessDenied` |
| `ListObjectsV2`, prefix 미지정 | `403 AccessDenied` |

조건부 업로드는 기존 객체 보호 경로의 실검증이며 신규 키 생성 `200` 성공을 검증한 것은 아니다.
새 이미지나 테스트 객체를 게시하지 않았고 원본 객체를 교체·삭제하지 않았다.
다른 버킷 접근과 객체 삭제는 연결 정책에 포함되지 않은 것을 확인했지만,
다른 실제 버킷 대상 요청·삭제 요청·IAM 시뮬레이터로 거부를 재검증하지는 않았다.
없는 키를 삭제하는 요청도 버전 관리 버킷에서는 삭제 마커를 만들 수 있어 검증에 사용하지 않았다.
이 결과는 Batch 실행 역할의 읽기·쓰기 거부 검증을 대신하지 않는다.

## 전달 묶음

Git 제외 경로 `artifacts/food-image-migration/2026-10-22/`에 다음 파일을 준비했다.

| 파일 | 내용 |
| --- | --- |
| `food-images-upload-bundle.tar` | 최종 PNG 62개, `image-manifest.json`, `scripts/upload_food_images.py` — 총 64개 파일 |
| `food-images-upload-bundle.sha256` | 전달 묶음 전체 해시 |
| `upload-coverage.data` | 로컬 업로드 도구 검증의 커버리지 데이터 |
| `upload-result.json` | 실제 개발 업로드·S3 목록·접근 경로 검증 완료 요약 |

묶음의 모든 파일을 다시 읽어 원본과 해시를 대조했다.
DB 스냅샷·`.env`·인증정보·후보 이미지·참고 이미지는 포함하지 않는다.
도구나 최종 이미지가 바뀌면 묶음과 해시도 다시 생성해야 한다.

승인된 IAM 주체로 CloudShell을 열고 묶음을 업로드한다.
해시를 비교한 뒤 새 작업 디렉터리에 풀어 기존 파일 덮어쓰기를 피한다.
버킷명과 기본 URL은 관리자가 확인한 개발 스택 Outputs를 사용하며 저장소에 기록하지 않는다.

```bash
sha256sum food-images-upload-bundle.tar
mkdir food-image-upload-20261022
tar -xf food-images-upload-bundle.tar -C food-image-upload-20261022
cd food-image-upload-20261022
python3 scripts/upload_food_images.py --manifest image-manifest.json --source-root .
```

기대 dry-run 결과는 이미지 62개, 159,155,761바이트다.
개발 환경 값이 맞는지 확인하고 실행한다.

```bash
python3 scripts/upload_food_images.py \
  --manifest image-manifest.json \
  --source-root . \
  --bucket "$FOOD_IMAGES_S3_BUCKET" \
  --base-url "$FOOD_IMAGES_BASE_URL" \
  --apply
```

`FOOD_IMAGES_S3_BUCKET`, `FOOD_IMAGES_BASE_URL`은 이 작업용 CloudShell 변수이며
애플리케이션의 실제 `.env`를 수정하는 절차가 아니다.
권한이나 통신 오류가 발생하면 중단하고 원인을 해결한 뒤 같은 명령을 다시 실행한다.
부분 업로드된 동일 객체는 검증 후 재사용한다. 409 충돌도 원인 확인 후 재실행한다.
CloudFront가 이전 누락 응답을 캐시한 경우 오류 TTL 10초가 지난 후 재실행한다.
메타데이터가 다른 객체는 자동으로 수정하거나 교체하지 않는다.

## 검증 범위와 남은 확인

2026-10-22 회귀 테스트 17개와 실제 62개 원본을 사용하는 CLI dry-run을 실행했다.
변경 파일의 실행문 152개와 분기 56개는 커버리지 100%, 미커버 라인·분기는 없다.
테스트는 조건부 요청, 동일 객체 재사용, 동시 생성 충돌, root·다른 계정·운영 버킷 거부,
경로 탈출·심볼릭 링크·원본 변경, 메타데이터·다운로드 불일치와 오류 응답 비노출을 확인한다.
AWS 호출과 HTTP 다운로드는 회귀 테스트에서 대역을 사용한다.
이번 개발 실행에서는 같은 도구로 실제 S3 업로드와 CloudFront 다운로드 검증도 완료했다.

운영 DB 전체 경로·서버 파일 대조와 운영 스택 구성은 남아 있다.
Backend의 이미지 URL은 아직 전환하지 않는다.

참고: [AWS 조건부 쓰기](https://docs.aws.amazon.com/AmazonS3/latest/userguide/conditional-writes.html),
[PutObject CLI](https://docs.aws.amazon.com/cli/latest/reference/s3api/put-object.html),
[HeadObject 권한](https://docs.aws.amazon.com/AmazonS3/latest/API/API_HeadObject.html).
CloudShell 권한은 [AWS CloudShell IAM 지침](https://docs.aws.amazon.com/cloudshell/latest/userguide/sec-auth-with-identities.html)을 따른다.
