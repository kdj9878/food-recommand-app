# 개발 DB·실제 컨테이너의 음식 이미지 검증

2026-10-24 사용자가 기존 로컬 개발 DB를 검증 대상으로 선택했다.
Backend·Batch 실행 JAR를 각각 빌드하고 Java 21 컨테이너에서 기동해 실제 API와 개발 S3·CloudFront를 검증했다.
운영 DB·서버 배포·기기 표시 검증은 포함하지 않는다.

## 실행 범위

- 기존 로컬 MySQL·Redis 사용, 기존 `.env`와 AWS 설정 파일 보존
- 각 모듈의 `./gradlew bootJar` 산출물을 공식 `eclipse-temurin:21-jdk-alpine` 컨테이너에 읽기 전용 마운트
- Backend·Batch HTTP 포트는 호스트의 `127.0.0.1:18080`·`127.0.0.1:18081`로만 공개
- `prod` 프로필의 스키마 검증 사용, `ddl-auto=validate`·Flyway 비활성화·Batch 스키마 초기화 `never` 명시
- Batch 설정의 Job·품질 검사 활성화 변수 11개를 모두 `false`, 시작 시 수집도 비활성화
- Backend 이미지 origin은 개발 CloudFront, Batch는 개발 버킷·서울 리전의 `s3` 모드
- 실행 중 필요한 이미지·DB 호스트 설정만 컨테이너 환경변수로 적용, 기존 파일 변경 없음

전체 DB 마이그레이션·시드 입력·수집·집계·retention Job은 실행하지 않았다.
기존 EC2 배포용 Compose나 Dockerfile로 만든 최종 배포 이미지를 실행한 검증은 아니다.
배포 시 이미지 빌드·비루트 사용자·마운트·네트워크·실행 역할 검증은 별도로 필요하다.

## 실제 결과

| 확인 항목 | 결과 |
| --- | --- |
| Backend·Batch 기동 | 두 컨테이너 `/actuator/health` HTTP 200·`UP` |
| 검색 | 실제 API 기본 최대 20개 반환, 각 `imageUrl`과 상세 응답 일치 |
| 추천 | 게스트 추천 10개, 각 `imageUrl`과 상세 응답 일치 |
| 좋아요 | 기존 개발 좋아요 4개 조회, 각 `imageUrl`과 상세 응답 일치 |
| 전체 음식 상세 | 개발 DB 음식 61개의 상세 API 응답이 개발 CloudFront 절대 URL 반환 |
| 응답 계약 | 검사한 음식 응답에 `englishName` 미노출 |
| 실제 CDN 파일 | API URL 61개 모두 GET 200·`image/png`, 전체 본문 SHA-256이 이전 업로드 manifest와 일치 |
| Backend 직접 이미지 요청 | `/assets/images/foods/kimchi-jeon.png` HTTP 404 |
| 컨테이너 S3 인증 | Batch 전용 SSO 토큰으로 실제 Spring의 `S3FoodImageAvailability` Bean 검사 성공 |
| 기존·없는 S3 키 | 김치전 HEAD `true`, 없는 검사 키 HEAD `404` → `false` |

좋아요 검사는 기존 개발 데이터의 소유자를 읽기 조회하고 로컬 JWT 설정으로 짧은 검사용 토큰을
메모리에서 생성해 GET을 호출했다. 토큰·회원 식별자·비밀 값은 문서나 결과 로그에 기록하지 않았다.
로그인·refresh·동의·좋아요 추가/삭제 API는 호출하지 않았다.

Batch 컨테이너에는 기존 AWS config와 **Batch 전용 세션의 토큰 파일 한 개만** 읽기 전용으로
마운트했다. DB 터널 토큰과 credentials 파일은 마운트하지 않았다.
컨테이너 안의 진단 프로세스가 같은 실행 JAR의 Spring 구성을 로딩해 S3 Bean을 조회했다.
따라서 호스트 CLI 인증 성공만으로 컨테이너 인증을 대신한 결과가 아니다.
SSO 만료 시 토큰 갱신·재로그인은 별도로 필요하며 장기 실행 서버의 인증 방식으로 사용하지 않는다.

## 데이터 차이와 남은 검사

개발 S3 원본은 62개지만 현재 로컬 DB는 61개다. 차이는 `kimchi-jeon` 한 개이며,
사용자가 앞서 운영 DB에 반영한 사실을 로컬 DB에도 반영된 것으로 간주하지 않았다.
이번 검사는 로컬 DB를 수정하지 않았다. 김치전은 실제 S3 HEAD 검사로 확인했고,
김치전의 로컬 API 응답은 검사 대상에 포함하지 않았다.

검증 완료 후 이번에 만든 앱 컨테이너 두 개를 종료·제거했다.
기존 MySQL·Redis는 유지했다. 검증용 설정을 기존 `.env`에 영구 반영하지 않았다.

다음은 실제 기기에서 추천·상세·검색 후 상세·좋아요·룰렛 이미지와 실패 플레이스홀더를
확인하는 단계다. 동일 키 이미지 교체와 앱 캐시 검증은 승인된 교체 이미지가 준비된 뒤 진행한다.
캐시 계약과 전체 진행 상태는 [음식 이미지 전환 검증](food-image-rollout.md)을 참고한다.
