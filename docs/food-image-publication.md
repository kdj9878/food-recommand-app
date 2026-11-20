# 승인 음식 이미지의 공용 S3 게시

개발·운영 공용 버킷에는 WebP만 신규 게시한다.
새 게시·교체는 `scripts/publish_webp_food_image.py`와
[WebP 변환 절차](food-image-optimization.md)를 사용한다. PNG 원본은 로컬에 보존한다.

서버 배포 시 `publish-food-images` Job은 main에 병합된 PNG와 시드를 배포 승인 원본으로 사용한다. `scripts/deploy_food_images.py`는 마지막 성공한 서버 배포 커밋 이후 변경된 PNG와 신규 시드 음식의 이미지만 검증·WebP 변환·S3 게시한다. 설명·태그만 변경하거나 이미지 변경이 없으면 변환과 AWS 요청을 생략한다. 여러 커밋이나 실패한 배포 뒤의 재시도에서도 마지막 성공 기준을 유지한다. 로컬 검토용 artifacts는 CI에 전달하지 않는다. 신규 S3 객체는 조건부 생성하고 동일 SHA-256 객체는 재사용한다. 다른 객체는 현재 원격 체크섬·VersionId·ETag를 기준으로 버전을 보존하여 교체하고 CDN 캐시를 갱신한다. 동시 원격 변경은 조건부 쓰기로 거부한다.

성공 이력이 없거나 해당 성공 버전에 자동 게시 도구가 없으면 최초 전체 게시로 처리한다. WebP 변환 도구·Pillow 의존성이 변경되어도 전체를 재변환한다. 평소에는 변경 없는 원격 이미지의 유실을 조회하지 않으므로 복구가 필요하면 수동 워크플로의 `full_food_images=true` 또는 CLI의 `--full`을 지정한다. CLI의 `--since <성공한_배포_전체_SHA>`가 변경분 기준이며, 생략하면 전체 처리한다. 존재하지 않거나 현재 커밋의 조상이 아닌 기준 SHA는 배포를 중단한다. 기준 조회의 API 오류를 최초 배포로 해석하지 않는다.

게시 대상이 있을 때 `production 필수 변수 누락` 오류는 GitHub production Environment의 `FOOD_IMAGES_S3_BUCKET`, `FOOD_IMAGES_BASE_URL`, `FOOD_IMAGES_DISTRIBUTION_ID` 등록 여부를 확인한다. 필수 설정의 실제 값은 오류에 표시하지 않는다. AWS 실패는 작업명과 오류 코드(예: `get-distribution`, `AccessDenied`)로 구분하고, 그 외 실패는 원본 선택·변환, 배포 설정, S3·CloudFront 게시 중 실패 단계와 오류 종류를 기록한다. 자격 증명·AWS 원문 stderr·설정 값은 출력하지 않는다.

모든 이미지의 S3 메타데이터·CloudFront 다운로드 해시 검증이 끝나야 EC2 배포·Flyway가 진행된다. 이미지 파일은 Backend 컨테이너에 복사하지 않는다. 실패 후 재실행은 이미 게시한 객체를 재사용하고 남은 CDN 캐시를 갱신한다. 일부 게시 후 실패해도 원격 객체를 자동 롤백·삭제하지 않는다. 복구용 이전 버전 정보는 workflow artifact의 JSONL에 보존한다. 설정은 [서버 배포 가이드](server-deployment-pipeline.md#9-github-environment와-변수-등록)를 따른다.

교체의 ETag 조건부 쓰기는 [AWS S3 조건부 쓰기 계약](https://docs.aws.amazon.com/AmazonS3/latest/userguide/conditional-writes.html)에 따른다.

이 문서의 나머지 절차는 개별 이미지의 수동 게시·교체·복구에 사용한다.
`scripts/publish_webp_food_image.py`는 음식 한 개씩 처리하며 기본 동작은 AWS 요청과 파일 변경이 없는 계획 출력이다.
`scripts/inspect_food_image.py`는 로컬 PNG 승인 계획 확인용이며 `--apply`를 거부한다.
별도 이름의 운영 버킷과 root는 도구에서 거부하며 현재 공용 버킷 이름은 기존 생성 이름을 유지한다.

## 승인과 게시의 구분

| 상태 | 의미 |
| --- | --- |
| 신규 이미지 평가·로컬 적용 완료 | 시각 명세, 승인 점수, 선택 후보와 최종 이미지 해시가 일치 |
| 재생성 요청 `COMPLETED` | 사람이 승인한 후보가 로컬 최종 이미지에 적용됨. S3 게시 완료를 뜻하지 않음 |
| 게시 결과 `verified: 1` | S3 메타데이터·체크섬과 CloudFront 실제 다운로드 해시까지 검증 완료 |

신규 이미지는 기존 자동화의 사실성 승인 기준을 재검사한다.
재생성 이미지는 `approvedAt`이 있는 `COMPLETED` 요청과 요청 ID, 선택 후보·적용 해시,
현재 이미지 대비 개선 기준까지 다시 검사한다. 선택 후보 파일이 없거나 프로젝트 밖 파일·심볼릭 링크이면 거부한다.
최종 PNG의 전체 청크 CRC, 941×1672 RGB/RGBA 규격을 확인한다.

## 신규 이미지

먼저 기존 생성·승인 절차로 `evaluation.json`과 최종 PNG를 확정하고
[WebP 변환 절차](food-image-optimization.md)에 따라 새 산출물 디렉터리를 만든다.

```bash
python3 scripts/publish_webp_food_image.py \
  --english-name <englishName> \
  --manifest '<새_산출물>/webp-manifest.json'
```

계획의 `mode=create`, 객체 키와 SHA-256을 검토한 뒤 승인된 IAM 사용자·역할에서 실행한다.

```bash
python3 scripts/publish_webp_food_image.py \
  --english-name <englishName> \
  --manifest '<새_산출물>/webp-manifest.json' \
  --bucket "$FOOD_IMAGES_S3_BUCKET" \
  --base-url "$FOOD_IMAGES_BASE_URL" \
  --apply
```

기존 `upload_food_images.py`의 조건부 신규 업로드를 재사용한다.
동일 객체는 검증 후 재사용하며 다른 기존 객체는 덮어쓰지 않는다. 승인 검증 후 WebP를 임시 사본으로
고정하고 해시를 다시 확인한다. 신규 키의 기존 404 캐시 때문에 검증이 실패하면 오류 TTL 경과 후 같은 명령을 재실행한다.
업로드·CloudFront 검증이 끝난 뒤 Batch 수집을 실행한다. S3 모드의 Batch는 업로드 전 신규 음식을 건너뛴다.

## 승인된 재생성 이미지 교체

`approve-regeneration`과 `apply-regeneration`을 마친 요청 ID를 명시한다.
이전 WebP 산출물과 manifest를 보존해야 승인된 이전 PNG 해시를 이전 WebP 해시에 연결할 수 있다.

```bash
python3 scripts/publish_webp_food_image.py \
  --english-name <englishName> --request-id <requestId> \
  --manifest '<새_산출물>/webp-manifest.json' \
  --previous-manifest '<이전_산출물>/webp-manifest.json'

python3 scripts/publish_webp_food_image.py \
  --english-name <englishName> --request-id <requestId> \
  --manifest '<새_산출물>/webp-manifest.json' \
  --previous-manifest '<이전_산출물>/webp-manifest.json' \
  --bucket "$FOOD_IMAGES_S3_BUCKET" \
  --base-url "$FOOD_IMAGES_BASE_URL" \
  --distribution-id "$FOOD_IMAGES_DISTRIBUTION_ID" \
  --apply
```

실행 순서는 다음과 같다.

1. 공용 버킷·동일 계정 IAM 주체, 배포 도메인과 S3 원본의 대응 확인
2. 버킷 버전 관리 활성화, 현재 S3 객체 SHA-256과 승인 당시 이전 해시의 일치 확인
3. 이전 `VersionId`로 객체를 다시 조회해 복구 가능한 버전과 해시 확인
4. 이전 VersionId·ETag를 Git 제외 `artifacts/food-image-publication/{englishName}-{requestId}-webp.jsonl`에 기록·디스크 반영
5. 현재 ETag에 대한 `If-Match` 조건으로 업로드하고 새 버전 이력 추가
6. S3의 전체 SHA-256·크기·형식·캐시·암호화 검증
7. 해당 WebP 경로 하나만 CloudFront invalidation 요청, 최대 30번 상태 확인(확인 사이 2초 대기)
8. 무효화 완료 후 CloudFront GET 200·전체 이미지 다운로드 해시 검증, `verified` 이력 추가

409·412 충돌은 자동 덮어쓰기나 무조건 재시도 없이 중단한다.
원격 이미지가 승인 당시 이전 해시와 다르면 새 상태를 검토해야 한다.
S3 쓰기 후 invalidation·다운로드 검증이 실패해도 로컬 복구 이력을 유지한다.
같은 요청으로 재실행하면 이미 쓴 동일 객체는 다시 덮어쓰지 않고 무효화·검증을 재개한다.
같은 내용이 원격에 있으나 대응하는 `prepared` 복구 이력이 없으면 교체 완료로 추정하지 않는다.
요청별 CallerReference를 유지해 재실행 시 같은 invalidation을 재사용한다.

이력 파일은 append 방식이며 기존 이력을 지우거나 임의로 편집하지 않는다.
원격 변경 후 실행 환경을 옮길 때는 해당 이력을 함께 보존해야 한다.
복구가 필요하면 관리자가 기록된 이전 버전을 검토하고 별도 복구·invalidation 작업을 수행한다.
도구는 객체 삭제나 자동 롤백을 하지 않는다. S3 게시·복구는 DB 값을 변경하지 않는다.

조건부 쓰기는 [AWS S3 조건부 요청](https://docs.aws.amazon.com/AmazonS3/latest/userguide/conditional-writes.html),
무효화 재사용은 [CloudFront CallerReference 계약](https://docs.aws.amazon.com/cloudfront/latest/APIReference/API_InvalidationBatch.html)을 따른다.
Flutter·브라우저 내부 캐시는 별도이므로 실제 앱의 교체 표시 검증도 배포 단계에서 수행한다.

## 실행 권한과 전달

기존 업로드 정책 외에 교체 실행에는 `s3:GetBucketVersioning`과 해당 배포의
`cloudfront:GetDistribution`, `cloudfront:CreateInvalidation`, `cloudfront:GetInvalidation`이 필요하다.
정책 원본은 [`deploy/food-images-stack.json`](../deploy/food-images-stack.json)이며,
실행 전에 실제 배포된 정책과 연결 대상을 확인한다. 역할 연결은 실제 대상 검토 후 별도 수행한다.
기존 광범위 S3 권한이나 CloudShell 사용 승인이 CloudFront 권한 추가 승인을 뜻하지 않는다.

게시 도구는 PNG 승인 산출물을 로컬에서 읽는다. PNG를 원격으로 전달하지 않도록
AWS CLI 인증이 준비된 로컬 환경에서 실행한다.
실행에는 다음 파일이 필요하다.

- `scripts/publish_webp_food_image.py`, `scripts/food_image_publication.py`, `scripts/food_image_assets.py`, `scripts/upload_food_images.py`
- `seed/cuisines/`와 교체 시 `seed/food-image-regeneration-requests.json`
- 대상 `assets/images/foods/{englishName}.png`
- 대상 `artifacts/food-image-review/{englishName}/`의 시각 명세·후보·평가
- 현재 WebP 산출물과 manifest, 교체 시 이전 WebP 산출물과 manifest
- 재개 작업이면 기존 `artifacts/food-image-publication/`의 해당 요청 이력

프로젝트 상대 경로를 유지한다. 원격 S3로 전송되는 파일은 검증된 WebP 사본뿐이다.
`--root`는 로컬 프로젝트 루트이며 기본값은 스크립트가 속한 저장소 루트다.
실제 버킷·도메인·배포 ID는 작업용 환경변수로만 전달하고 문서에 기록하지 않는다.

예약 작업은 로컬 승인 적용 후 계획을 출력하고 게시 대기 상태를 보고한다.
현재 예약 작업이 `--apply`로 자동 게시하도록 변경한 것은 아니다.

## 구현 검증

승인 누락·점수 미달·원본 변경·경로 탈출·심볼릭 링크, 조건부 쓰기 충돌,
복구 버전 불일치·이력 손상, 무효화 지연 후 재개와 원격 대상 불일치를 확인한다.
AWS·HTTP 요청은 회귀 테스트에서 대역을 사용한다. 자동 테스트 통과만으로 실제 원격 게시·교체 검증을 대신하지 않는다.

## 배포·교체 확인

인프라·권한·환경설정은 실제 실행 대상에서 확인하며 과거 이전 기록의 완료 상태를 재사용하지 않는다.

| 확인 대상 | 기준 |
| --- | --- |
| 스택·원본 | 스택 정상 상태, CloudFront `Deployed`, 비공개 S3·OAC, SSE-S3·버전 관리와 HTTPS 확인 |
| 리소스 대응 | 스택 Outputs의 `BucketName`, `DistributionId`, `FoodImagesBaseUrl`과 실제 S3 원본·게시 대상 일치 |
| 권한 연결 | `BatchReadPolicyArn`은 Batch 실행 주체에 읽기만 허용, `UploadPolicyArn`·`InvalidationPolicyArn`은 해당 게시 주체에 필요한 범위만 연결 |
| SDK 접근 | 최종 배포 이미지·Compose의 실제 Batch 프로세스에서 기존 WebP HEAD 성공·없는 키 404·권한 오류 실패 확인 |
| 배포 구성 | 비루트 사용자, 마운트·네트워크, 실행 컨테이너의 이미지 설정 반영 확인. CLI 접근 성공으로 Java SDK 인증 검증을 대신하지 않음 |
| API·CDN | 검색·추천·상세·좋아요의 절대 WebP URL과 CDN GET 200·형식·전체 해시 대조 |
| 실제 기기 | 추천·상세·검색 후 상세·좋아요·룰렛 정상 표시와 실패 플레이스홀더·나머지 기능 유지 |
| 교체·복구 | 이전 VersionId·ETag와 해시 확보, 조건부 쓰기·invalidation 완료·새 GET 해시 및 복구 절차 확인 |

권한 연결 시 기존 ECR·SSM·DB 터널 권한을 보존하고 업로드·삭제 권한을 Batch 역할에 추가하지 않는다.
같은 EC2의 Backend·Batch는 인스턴스 역할만으로 컨테이너별 권한 격리가 보장되지 않는다.
S3 직접 익명 접근 차단과 CloudFront 공개 이미지 접근은 별도로 확인한다.

환경설정 파일은 존재와 필요한 키부터 확인하고 최소 항목만 수정한다. 비밀 값이나 전체 Compose 구성을 출력하지 않는다.
`validate-env.sh`의 형식 검사는 실제 리소스 대응·권한 검증을 대신하지 않는다.
운영 반영은 [서버 배포 절차](server-deployment-pipeline.md)의 `develop -> main` PR·필수 CI·명시적 병합 지시를 따른다.

실제 기기 재시작 검증에는 개발 앱 ID·Firebase·로컬 API가 일치하는 Profile 빌드를 사용하고 기존 앱·세션·저장 데이터를 초기화하지 않는다.
Debug 앱의 홈 화면 재실행 제한과 API 전체 실패·캐시 재사용을 이미지 오류 표시 검증으로 오인하지 않는다.
실패 조건은 HTTP 404·잘못된 이미지 본문 등의 재현 방법과 결과를 기록하며 실제 S3 객체 삭제나 DB 경로 변경으로 시험하지 않는다.
교체 전 이미지를 본 앱과 완전히 종료·재시작한 앱을 비교한다. CloudFront invalidation과 응답의 TTL은 Flutter 메모리 캐시를 제거하지 않는다.

과거 기록의 미완료 범위는 [Notion S3 이전 기록](https://app.notion.com/p/6cc02e5184fb83db87e8015b1f88edf8)에서 관리한다.
기기 실패 조건·원격 교체와 캐시·최종 배포 환경, 운영 서버 PNG 원본 해시 대조,
신규 게시·다른 버킷 및 삭제 거부 실요청, 김치전의 로컬 API와 전체 Job 검증은
실행 환경과 승인 범위에 맞춰 수행 여부·결과 또는 제외 근거를 기록한다.
검증을 위해 승인 없는 교체·테스트 객체 생성·Job 실행을 수행하지 않는다.

관련 문서: [생성·승인 운영](automation/food-image-generation-automation.md),
[WebP 운영 가이드](food-image-optimization.md),
[Notion S3 이전 기록](https://app.notion.com/p/6cc02e5184fb83db87e8015b1f88edf8).
