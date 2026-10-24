# 승인 음식 이미지의 공용 S3 게시

2026-10-24 이후 개발·운영 공용 버킷에는 WebP만 신규 게시한다.
새 게시·교체는 `scripts/publish_webp_food_image.py`와
[WebP 변환 절차](food-image-optimization.md)를 사용한다. PNG 원본은 로컬에 보존한다.

7단계는 생성·승인된 로컬 결과와 S3 게시를 연결한다.
`scripts/publish_webp_food_image.py`는 음식 한 개씩 처리하며 기본 동작은 AWS 요청과 파일 변경이 없는 계획 출력이다.
`scripts/publish_food_image.py`는 로컬 PNG 승인 계획 확인용이며 `--apply`를 거부한다.
개발 AWS 정책 갱신과 `S3IAMUser`의 제한 업로드 정책 연결은 2026-10-23 완료했다.
캐시 무효화 정책 연결이나 이미지 교체는 수행하지 않았다.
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
로컬 템플릿에는 버킷 한정 `GetBucketVersioning`과 배포 한정 `GetDistribution`을 추가했다.
개발 스택에는 2026-10-23 관리 IAM 사용자로 반영하고 `UPDATE_COMPLETE`를 확인했다.
업로드·캐시 무효화 정책의 기본 버전은 각각 `v2`다. 업로드 정책만 `S3IAMUser`에 연결했고
캐시 무효화 정책은 미연결이다. 역할 연결은 실제 대상 검토 후 별도 수행한다.
기존 광범위 S3 권한이나 CloudShell 사용 승인이 CloudFront 권한 추가 승인을 뜻하지 않는다.

게시 도구는 PNG 승인 산출물을 로컬에서 읽는다. PNG를 원격으로 전달하지 않도록
AWS CLI 인증이 준비된 로컬 환경에서 실행한다.
실행에는 다음 파일이 필요하다.

- `scripts/publish_webp_food_image.py`, `scripts/publish_food_image.py`, `scripts/food_image_assets.py`, `scripts/upload_food_images.py`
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

2026-10-23 기존 PNG 게시 구현 검증 이후 WebP 전용 게시로 전환했다.
현재 경량화·업로드 검증 결과는 [WebP 전환 검증](food-image-optimization.md)을 기준으로 확인한다.
승인 누락·점수 미달·원본 변경·경로 탈출·심볼릭 링크, 조건부 쓰기 충돌,
복구 버전 불일치·이력 손상, 무효화 지연 후 재개와 원격 대상 불일치를 확인한다.
AWS·HTTP 요청은 회귀 테스트에서 대역을 사용한다. 기존 이미지 62개의 WebP 신규 게시·CDN 검증은 완료했으며 재생성 이미지의 실제 원격 교체는 수행하지 않았다.

관련 문서: [생성·승인 운영](automation/food-image-generation-automation.md),
[기존 개발 이미지 업로드](food-image-upload.md), [인프라와 역할](food-image-infrastructure.md).
