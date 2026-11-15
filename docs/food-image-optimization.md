# 음식 이미지 WebP 운영 가이드

로컬 PNG는 원본으로 보존하고 S3의 표시용 WebP를 앱에 제공한다.
개발과 운영은 **현재 생성된 같은 S3 버킷·같은 CloudFront origin**을 참조한다.
기존 버킷 이름에 들어 있는 개발 표기는 생성 당시 이름이며 새 운영 버킷을 만들거나 이름을 바꾸지 않는다.
실제 계정·버킷·도메인 값은 저장소에 기록하지 않고 기존 스택 Outputs를 사용한다.

## 원본·파생본 계약

| 위치 | 역할 |
| --- | --- |
| 로컬 `assets/images/foods/<slug>.png` | 승인된 원본·재생성·복구 자료, 그대로 보존 |
| S3 `assets/images/foods/webp-v1/<slug>.webp` | 개발·운영 공통 표시 파일 |
| DB `/assets/images/foods/<slug>.png` | 기존 식별 경로 유지, 마이그레이션 없음 |
| API `imageUrl` | 항상 공통 CloudFront의 `/assets/images/foods/webp-v1/<slug>.webp` |

해상도는 941×1672 그대로 유지하고 Pillow WebP quality 82·method 6으로 변환한다.
각 원본의 승인된 manifest SHA-256을 입력으로 사용하며 생성 후 재디코딩·크기·해시를 검증한다.
원본보다 크거나 같은 출력은 게시 대상에서 제외하는 대신 실행을 실패시켜 조용한 품질·용량 회귀를 막는다.
출력 디렉터리는 새 이름만 허용하며 기존 결과를 덮어쓰지 않는다.

## 변환과 신규 게시

`scripts/requirements-images.txt`의 Pillow를 사용하는 별도 Python 환경을 준비한다.
기존 가상 환경이나 설정 파일을 덮어쓰지 않는다. CI에서는 같은 의존성을 설치한다.

```bash
python3 -m pip install -r scripts/requirements-images.txt
python3 scripts/optimize_food_images.py \
  --manifest '<검증된_PNG_manifest.json>' \
  --source-root . \
  --output-root '<새_산출물_디렉터리>'
python3 scripts/upload_food_images.py \
  --manifest '<산출물_디렉터리>/webp-manifest.json' \
  --source-root '<산출물_디렉터리>'
```

두 번째 명령은 dry-run이다. 게시용 IAM 사용자·역할로 공용 대상과 STS 호출 주체를 확인한 후
`--bucket '<공용_버킷>' --base-url '<공용_CloudFront_origin>' --apply`를 추가한다.
root·로컬 장기 access key는 사용하지 않는다. 신규 키만 `If-None-Match: *`로 쓰며
같은 키가 이미 있으면 내용·메타데이터 일치 시에만 재사용한다.
S3 체크섬·암호화·콘텐츠 유형과 CloudFront 전체 GET 해시 검증을 마친 뒤 WebP 제공 코드를 배포한다.
업로더와 교체 함수는 PNG 대상을 AWS 요청 전에 거부한다. PNG manifest는 로컬 변환 입력으로만 사용한다.

과거 변환·게시 수량, 용량 감소와 실환경 검증 결과는
[Notion S3 이전 기록](https://app.notion.com/p/6cc02e5184fb83db87e8015b1f88edf8)에서 관리한다.
기존 원격 PNG의 정리는 전환·복구 범위를 확인한 별도 작업이다.

## Backend·Batch 설정

개발과 운영 Backend·Batch에 동일한 설정을 적용한다.

```dotenv
# Backend
FOOD_IMAGES_BASE_URL=<공용_CloudFront_HTTPS_origin>

# Batch
FOOD_IMAGE_STORAGE_TYPE=s3
FOOD_IMAGES_S3_BUCKET=<공용_음식_이미지_버킷>
AWS_REGION=ap-northeast-2
```

이미지 형식을 고르는 환경변수 없이 Backend·S3 모드 Batch 모두 WebP만 사용한다.
업로더와 교체 함수 모두 PNG를 AWS 호출 전에 거부하고 이전 PNG CLI의 `--apply`도 차단한다.
WebP 누락 시 PNG로 되돌아가지 않는다. Backend는 표준 음식 PNG 상대 경로를
WebP 경로로 변환하고 외부 절대 URL은 보존한다.
S3 모드 Batch는 WebP 게시 여부를 HEAD로 확인하며 PNG만 있는 신규 음식은 등록하지 않는다.
`local` 모드는 기존 로컬 PNG 존재 검사 그대로이며 공용 S3 게시 검증을 대신하지 않는다.
Backend는 S3 자격 증명 없이 URL만 반환한다. Batch 실행 주체는 공용 버킷의 읽기 권한만 필요하다.
로컬 검증용 SSO 사용자와 운영 EC2 역할은 별도로 유지한다.
운영 서버의 실제 env·실행 역할 연결과 배포는 [서버 배포 절차](server-deployment-pipeline.md)를 따른다.

## 이후 신규·교체 게시

먼저 기존 시각 승인 절차로 로컬 PNG를 확정하고 새 산출물 디렉터리에 WebP를 생성한다.
승인되지 않은 원본을 경량화만 했다는 이유로 게시할 수는 없다.

```bash
python3 scripts/publish_webp_food_image.py \
  --english-name '<slug>' \
  --manifest '<새_산출물>/webp-manifest.json'
```

dry-run 후 게시 대상과 `--apply`를 추가한다. 교체에는 승인된 `--request-id`,
`--previous-manifest '<이전_산출물>/webp-manifest.json'`, `--distribution-id`도 필요하다.
이전 산출물과 manifest를 보존해야 승인된 이전 PNG 해시를 실제 이전 WebP 해시에 연결할 수 있다.
WebP만 조건부 쓰기하고 이전 VersionId·ETag를 기록한 뒤 **WebP 경로**를 무효화한다.
같은 URL의 Flutter 메모리 캐시 갱신은 별도이며 공용 경로 교체는 개발·운영에 함께 영향을 준다.
기존 `publish_food_image.py` CLI는 승인 계획 확인만 허용하며 `--apply`를 거부한다.

원본 변환으로 네트워크 전송량은 줄지만 첫 연결 지연이나 연속 스와이프 대기가 모두 사라지는 것은 아니다.
기기·캐시와 배포 확인은 [게시 운영 가이드](food-image-publication.md#배포교체-확인)를 따른다.
