# 음식 이미지 S3 저장·제공 설계

작성일: 2026-10-22. 이전 작업의 1단계인 저장·제공 방식 결정 문서다.
아래 설정과 동작은 후속 구현의 기준이며, 현재 애플리케이션과 AWS에 적용된 상태를 의미하지 않는다.

## 제공 구조

```text
Flutter ── 음식 API 요청 ──> Backend ── 상대 이미지 경로 조회 ──> DB
Flutter <── CloudFront 절대 imageUrl ── Backend
Flutter ── HTTPS 이미지 요청 ──> CloudFront ── OAC 서명 요청 ──> 비공개 S3

승인된 로컬 이미지 ── 업로드 작업 ──> S3
Batch ── 신규 음식 이미지 HeadObject 확인 ──> S3
```

- 음식 사진은 공개 콘텐츠로 제공하고, CloudFront 조회에는 로그인이나 서명 URL을 요구하지 않는다.
- S3는 Block Public Access 전체 활성화, Object Ownership은 Bucket owner enforced로 구성한다.
- CloudFront는 S3 REST 원본과 OAC의 `always` 서명을 사용한다. S3 웹사이트 엔드포인트는 사용하지 않는다.
- 버킷 정책은 해당 배포의 `AWS:SourceArn`으로 제한한 CloudFront 서비스의 이미지 읽기만 허용한다.
- 이미지 전송은 CloudFront가 담당한다. Backend는 URL 조합만 담당하며 S3 조회·프록시 전송은 하지 않는다.
- 앱 로고, 참고 이미지, 후보 이미지와 검토 산출물은 업로드 대상에서 제외한다.

OAC 구성 기준은 [AWS 공식 문서](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/private-content-restricting-access-to-s3.html)를 따른다.

## 경로와 API 계약

| 항목 | 결정 |
| --- | --- |
| 승인된 로컬 원본 | `assets/images/foods/{slug}.png` 유지 |
| S3 객체 키 | `assets/images/foods/{slug}.png` — 맨 앞 `/` 없음 |
| DB `foods.image_url` | `/assets/images/foods/{slug}.png` 상대 경로 유지 |
| 이미지 기본 URL | 환경별 HTTPS origin. 경로·쿼리·fragment 없이 설정 |
| API 응답 | `{이미지 기본 URL}/assets/images/foods/{slug}.png` |
| CloudFront Origin Path | 비움. 객체 키 전체를 요청 경로와 일치시킴 |
| 파일 형식 | 기존 PNG 유지, `Content-Type: image/png` |

`slug`는 기존 `Food.imageSlug`와 이미지 생성 도구의 파일명 규칙을 유지한다.
음식 영문명은 내부 파일명 생성에만 사용하고 별도 API 필드로 노출하지 않는다.

Backend는 음식 조회와 추천, 좋아요 응답에 동일한 URL 변환 정책을 적용한다.
기본 URL의 마지막 `/`를 정규화해 중복 슬래시 없이 상대 경로와 결합한다.
기존 절대 HTTP(S) 이미지 URL이 발견되면 중복 결합하지 않고 유지하되,
이전 전 점검에서 해당 데이터의 출처와 이전 필요 여부를 확인한다.
로컬 개발에서도 이미지 기본 URL은 필수이며, Backend는 이미지 파일을 직접 제공하지 않는다.

공통 엔티티에는 버킷명, AWS 클라이언트와 환경별 도메인을 넣지 않는다.
현재 경로 계약을 유지하므로 이 설계 자체에 DB 스키마 변경이나 Flyway 마이그레이션은 없다.
운영 DB 값이 이 계약과 다른지는 2단계에서 별도로 점검한다.

## 환경과 설정

| 환경 | 저장·제공 방식 | 격리 기준 |
| --- | --- | --- |
| 로컬 개발 | 개발용 CloudFront 이미지 URL | Backend의 AWS 인증 없이 이미지 URL만 사용 |
| AWS 개발 검증 | 공용 비공개 S3와 CloudFront | 개발 읽기 역할·업로드 관리 주체 분리 |
| 운영 | 개발과 동일한 공용 S3와 CloudFront | 운영 실행 역할은 읽기만 허용 |

S3 리전은 기존 서버 배포 기준과 같은 서울 `ap-northeast-2`를 사용한다.
버킷 이름은 `recommend-food-food-images-{환경}-{고유접미사}` 규칙으로 정하고,
전역 이름 중복 여부를 AWS 구성 단계에서 확인한다. 실제 운영 식별자는 저장소에 기록하지 않는다.
2026-10-24 사용자 결정으로 기존 버킷·배포를 공용으로 사용하며 환경 접두사를 추가하지 않는다.
로컬 PNG 원본과 표시용 WebP를 구분한다. [최신 경량화 계약](food-image-optimization.md)을 따른다.

최초 전환은 각 CloudFront 배포의 기본 HTTPS 도메인을 사용한다.
사용자 지정 이미지 도메인은 필요할 때 추가하고 Backend 설정으로 전환한다.
Flutter에 버킷명이나 이미지 도메인을 별도로 하드코딩하지 않는다.

다음은 설정 계약이다. Backend의 `FOOD_IMAGES_BASE_URL`은 구현했으며,
Batch의 local/S3 존재 검사와 버킷 설정도 구현했다. 실제 운영 설정은 아직 전환하지 않았다.

| 설정 | 사용 주체 | 기본값·조건 |
| --- | --- | --- |
| `FOOD_IMAGES_BASE_URL` | Backend | 모든 환경에서 HTTPS origin 필수, 누락·빈 값·공백이면 시작 실패 |
| `FOOD_IMAGE_STORAGE_TYPE` | Batch | `local` 기본, AWS 환경은 `s3` |
| `FOOD_IMAGES_S3_BUCKET` | Batch·업로드 도구 | S3 모드 필수, 환경별 버킷 |
| `AWS_REGION` | Batch·업로드 도구 | S3 모드에서 `ap-northeast-2` 명시 |

키 접두사 `assets/images/foods/`는 경로 계약으로 고정한다.
Backend의 `FOOD_IMAGES_DIRECTORY`와 로컬 이미지 핸들러는 제거한다. Batch의 `food-image-directory`는 로컬 모드에 유지한다.
S3 모드의 필수 설정 누락은 시작 시 실패로 검출하고 로컬 모드로 조용히 전환하지 않는다.
실제 `.env` 변경은 해당 모듈 구현 단계에서 필요한 키만 최소한으로 수행한다.

## 권한과 업로드

| 주체 | 필요한 권한·범위 |
| --- | --- |
| CloudFront OAC | 해당 배포에서 이미지 접두사의 `s3:GetObject`만 허용 |
| Backend | S3 IAM 권한 불필요 |
| Batch | 이미지 접두사의 `s3:GetObject`로 `HeadObject`, 해당 이미지 전용 버킷의 `s3:ListBucket` |
| 업로드 작업 | 이미지 접두사에 한정한 업로드·조회·목록 권한 |
| 이미지 교체 작업 | 업로드 권한과 해당 CloudFront 배포의 invalidation 권한 |

Batch의 목록 권한은 없는 키의 `404`와 권한 부족 `403`을 구분하기 위한 용도다.
`HeadObject`에는 목록 요청용 prefix 파라미터가 없으므로 목록 권한에 `s3:prefix` 조건을 추가하지 않는다.
대신 목록 권한은 다른 데이터가 없는 환경별 이미지 전용 버킷으로 한정한다.
권한과 오류 코드는 [HeadObject 계약](https://docs.aws.amazon.com/AmazonS3/latest/API/API_HeadObject.html)을
기준으로 실제 AWS에서 검증한다.
`404`만 이미지 누락으로 처리하고, `403`은 권한 설정 오류로 실패시킨다.
timeout·5xx는 제한된 재시도 후 실패시키며 음식 누락으로 취급하지 않는다.
기존 음식의 처리 조건은 유지하고 신규 음식 등록에 앞서 S3 확인을 수행한다.

AWS 인증은 SDK 기본 자격 증명 체인을 사용한다. 운영은 EC2 역할 기반 임시 자격 증명을 사용하고,
로컬 업로드는 AWS 프로필 또는 임시 세션을 사용한다. 앱이나 저장소에 장기 접근 키를 넣지 않는다.
현재 Backend와 Batch가 단일 EC2에 있으므로 인스턴스 역할만으로 컨테이너별 권한 격리가 보장되지는 않는다.
Backend에는 AWS 연동 코드를 추가하지 않고, 컨테이너 역할 격리가 필요하면 별도 실행 역할 구조를 설계한다.

S3 기본 암호화는 SSE-S3, 복구는 버킷 버전 관리 활성화를 기준으로 한다.
이전 버전의 자동 만료는 최초 이전과 복구 검증이 끝난 뒤 보존 기간을 정해 추가한다.
승인된 최종 PNG만 업로드하고, 업로드 도구는 기본적으로 기존 키 덮어쓰기와 원격 삭제를 수행하지 않는다.
승인된 이미지 교체는 명시적인 교체 실행으로만 허용한다.

## 캐시와 이미지 교체

기존 이미지 승인·재생성 흐름이 같은 파일명을 교체하므로 최초 전환에서는 고정 키를 유지한다.
다음 값은 이 프로젝트의 초기 정책이며 AWS 기본값을 의미하지 않는다.

| 항목 | 초기 정책 |
| --- | --- |
| S3 `Cache-Control` | `public, max-age=300, s-maxage=86400` |
| CloudFront 캐시 TTL | Minimum 0초, Default 86400초, Maximum 86400초 |
| 캐시 키 | 쿠키·Authorization·쿼리 문자열 제외 |
| Viewer protocol | HTTP를 HTTPS로 리다이렉트 |
| 허용 메서드 | GET·HEAD. Web 교차 출처 검증이 필요하면 OPTIONS 추가 |
| 오류 캐시 | 403·404의 Error Caching Minimum TTL 10초 |

승인된 교체는 `기존 버전 복구 정보 확보 → 같은 키 업로드 → 해당 경로 invalidation → 완료 확인` 순서다.
invalidation은 CloudFront 캐시를 제거하며 브라우저·Flutter 내부 캐시까지 제거하지 않는다.
브라우저는 위 응답의 `max-age` 동안 기존 이미지를 사용할 수 있고, Flutter 캐시의 교체 동작은 앱 검증 대상이다.
즉시 교체 보장이 필요하면 후속 작업으로 콘텐츠 해시 기반 파일명과 DB 경로 갱신을 도입한다.
현재 계약에 없는 버전 쿼리를 임의로 추가하지 않는다.

Web을 지원할 때는 허용할 앱 origin을 확정하고 CloudFront 응답 헤더 정책과 필요한 S3 CORS를 함께 검증한다.
CloudFront TTL과 S3 헤더가 서로 충돌하지 않도록 실제 응답으로 확인한다.
캐시 정책은 [TTL 문서](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/Expiration.html),
교체의 한계는 [invalidation 문서](https://docs.aws.amazon.com/AmazonCloudFront/latest/DeveloperGuide/Invalidation.html)를 참고한다.

## 현재 코드와 후속 작업

| 현재 위치 | 확인한 동작 | 후속 변경 |
| --- | --- | --- |
| `common-module/.../domain/Food.java` | 생성·시드 갱신 시 상대 경로 저장 | 경로 계약 유지 |
| Backend 로컬 이미지 핸들러 | 제거 완료 | 음식 이미지 파일은 CloudFront에서 제공 |
| Backend 음식·좋아요 응답 매퍼 | 공통 URL 변환 적용 완료, 이미지 origin 필수 | 배포 시 환경별 이미지 origin 설정 |
| `lib/repositories/api_food_repository.dart` | 절대 URL 보존과 상대 경로 해석 회귀 테스트 통과 | 배포 후 실제 앱 이미지 표시 확인 |
| `batch/.../service/MukbangCollectionService.java` | 신규 음식만 local/S3 이미지 존재 검사, 404와 오류 구분 | 실제 AWS 실행 역할과 접근 검증 |
| `Dockerfile.backend` | 전체 `assets`를 런타임 이미지에 복사 | 안정화 후 음식 이미지 복사 의존 제거 |
| `Dockerfile.batch` | 시드 복사, 음식 이미지 복사 없음 | 배포 시 S3 모드와 버킷·리전 설정 |
| `scripts/food_image_assets.py`·이미지 자동화 | 로컬 승인 후 게시 계획 검증, 명시적 개발 S3 게시 도구 구현 | 실제 권한 반영·게시·앱 표시 검증 |

진행 순서는 `2. 데이터 점검 → 3. AWS 구성 → 4. 기존 이미지 업로드 → 5. Backend 구현
→ 6. Batch 구현 → 7. 생성 절차 연계 → 8~9. 앱·테스트·문서 → 10. 배포 → 11. 정리`다.
Backend와 Batch 구현은 운영 URL 전환 전에 모두 완료한다.

운영 전환은 S3 검증 후 Batch의 S3 모드를 적용하고 Backend 기본 URL을 전환한다.
장애 복구 시에도 유효한 이미지 origin을 설정하며 기본 URL을 비우는 방식으로 복구하지 않는다.
이미지 교체 오류는 S3 객체 버전 복구와 CloudFront invalidation으로 대응한다.
승인된 로컬 원본 이미지는 보존한다.

## 1단계 완료 범위

- 저장 키, 상대 DB 경로와 API 절대 URL 조합 규칙 결정
- 공용 버킷·배포와 실행 주체별 최소 권한·설정 계약 결정
- 비공개 원본, OAC 접근, 업로드·Batch 권한 기준 결정
- 고정 키에 맞춘 TTL·교체·복구 정책 결정
- AWS 리소스 생성, 이미지 업로드와 실행 코드 변경은 후속 단계

## 5단계 완료 범위

- 추천·검색·상세·좋아요 응답에 `FoodImageUrlResolver` 적용
- `FOOD_IMAGES_BASE_URL` 필수 검증 후 상대 경로에 HTTPS origin 결합
- 기존 HTTP(S) 절대 이미지 URL 보존, 잘못된 기본 URL은 애플리케이션 시작 시 검출
- DB·공통 엔티티 유지, Backend 로컬 음식 이미지 제공 제거
- Backend 테스트 377개와 Javadoc 검증 통과, URL 변환기의 라인·분기 커버리지 100%
- Flutter 정적 분석과 테스트 201개 통과, 절대 이미지 URL 보존 회귀 검증 포함
- 실제 환경 설정과 배포 전환은 미실행

## 6단계 구현 범위

- `FoodImageAvailability` 경계로 local/S3 검사 분리, 기존 음식은 저장소 호출 생략
- S3 모드의 버킷·리전과 유효 모드 검증, SDK 기본 자격 증명 체인 사용
- HeadObject 성공은 등록 허용, 404는 건너뛰고 커서 진행, 그 외 오류는 Job 실패
- SDK 표준 재시도 최대 3회, 시도당 5초·전체 20초 제한
- 로컬 HTTP 대역으로 실제 SDK HEAD·재시도 계약 검증, 실제 AWS 권한·네트워크 검증은 배포 전 후속 작업
- Batch 테스트 176개와 Javadoc 검증 통과. local/S3 검사 구현과 신규 음식 이미지 분기의 라인·분기 커버리지 100%
- 설정 클래스는 기존 JaCoCo 제외 규칙을 유지하며, 시작 시 검증·모드별 Bean 구성은 ApplicationContextRunner로 확인

## 7단계 구현 범위

- `scripts/publish_webp_food_image.py`로 승인된 로컬 PNG와 연결된 WebP의 신규·재생성 게시 계획과 명시적 실행 연결
- 평가·후보·최종 해시, PNG 전체 CRC와 규격 검증 후 임시 사본으로 고정
- 신규 키는 기존 조건부 업로드 재사용, 교체는 승인 당시 이전 SHA-256·복구 VersionId·ETag 검증 후 If-Match 쓰기
- 교체 경로만 CloudFront 무효화, 완료 후 전체 다운로드 해시 확인. 복구 이력 보존과 재개 지원
- 개발 버킷과 IAM 주체만 허용. 실제 AWS 정책 갱신·연결·이미지 교체·예약 자동 게시 변경은 미실행

## 8~9단계 로컬 검증과 배포 준비

- Flutter 이미지 위젯의 절대 URL 표시·로딩·오류·접근성과 동일 URL 캐시·제거 후 새 픽셀 수신 검증
- 배포 전 검사에 필수 이미지 HTTPS origin과 Batch S3 모드·버킷·서울 리전 검증 추가
- Flutter 정적 분석·테스트 205개 통과, 이미지 위젯 실행 라인 12개 커버리지 100%
- Python 테스트 71개 및 CI와 동일한 `verify-server.sh`의 공통 모듈·Backend·Batch 검사와 Javadoc 통과
- 서버 PR CI와 배포 검증 Job에 Python 회귀 테스트 연결
- 같은 URL의 앱 메모리 캐시 즉시 갱신은 미보장. 실제 기기 재시작 전후 비교는 후속 개발 배포 검증 항목
- 실제 AWS 정책·실행 역할·환경 설정 변경과 운영 배포는 미실행

게시 절차와 검증 범위는 [승인 이미지 S3 게시](food-image-publication.md)를 따른다.
실환경 검증과 배포 진입 조건은 [음식 이미지 전환 검증](food-image-rollout.md)을 따른다.

관련 문서: [서버 배포](server-deployment-pipeline.md),
[시드 반영 흐름](food-category-seed-processing-flow.md),
[이미지 생성 운영](automation/food-image-generation-automation.md),
[2단계 이전 전 점검 결과](food-image-migration-audit.md),
[3단계 AWS 인프라 구성](food-image-infrastructure.md).
