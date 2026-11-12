# 앱 버전 정책 조회

`GET /api/app/version-policy?platform=ios`

로그인·앱 버전 헤더 없이 조회 가능하다. 앱 시작 시 로그인 복원 전에 조회하고,
백그라운드 복귀와 보호 API의 HTTP 426 수신 시 다시 조회한다.
플랫폼은 `ios` 또는 `android`이며 다른 값은 공통 오류 형식의 400을 반환한다.

## 응답

활성 정책은 `200 OK`, `Cache-Control: no-store`로 반환한다.

```json
{
  "latestVersion": "1.3.0",
  "minimumSupportedVersion": "1.2.0",
  "storeUrl": "https://apps.apple.com/app/id123"
}
```

| 필드 | 의미 |
| --- | --- |
| `latestVersion` | 실제 스토어에 공개된 최신 앱 버전 |
| `minimumSupportedVersion` | 앱 사용을 허용하는 최소 공개 버전, 최신 버전 이하 |
| `storeUrl` | iOS는 apps.apple.com, Android는 play.google.com의 HTTPS 상세 주소 |

버전은 각 부분 9자리 이하 정수의 `major.minor.patch`다. 선행 0, 빌드 번호,
사전 출시 접미사는 허용하지 않으며 숫자 단위로 비교한다. 설치 버전이 최소 버전 미만이면
필수 업데이트, 최소 이상·최신 미만이면 선택 업데이트, 최신 이상이면 안내하지 않는다.

비활성 플랫폼은 본문 없는 `204 No Content`, `Cache-Control: no-store`를 반환한다.
정책 비활성은 앱 사용 허용을 의미한다. 정책에는 개인정보가 없으며 DB 테이블을 사용하지 않는다.

## 서버 설정

환경변수는 Backend의 배포 환경에 설정한다. 기존 `.env` 파일을 초기화하거나 덮어쓰지 않는다.

| 변수 | 기본값·계약 |
| --- | --- |
| `APP_VERSION_IOS_ENABLED` | false, iOS 정책 조회 활성화 |
| `APP_VERSION_IOS_LATEST_VERSION` | 활성화 시 필수 |
| `APP_VERSION_IOS_MINIMUM_SUPPORTED_VERSION` | 활성화 시 필수 |
| `APP_VERSION_IOS_STORE_URL` | 활성화 시 실제 iOS 스토어 상세 주소 필수 |
| `APP_VERSION_IOS_ENFORCE_API_VERSION` | false, iOS 보호 API 최소 버전 차단 |
| `APP_VERSION_ANDROID_ENABLED` | false, Android 정책 조회 활성화 |
| `APP_VERSION_ANDROID_LATEST_VERSION` | 활성화 시 필수 |
| `APP_VERSION_ANDROID_MINIMUM_SUPPORTED_VERSION` | 활성화 시 필수 |
| `APP_VERSION_ANDROID_STORE_URL` | 활성화 시 실제 Android 스토어 상세 주소 필수 |
| `APP_VERSION_ANDROID_ENFORCE_API_VERSION` | false, Android 보호 API 최소 버전 차단 |
| `APP_VERSION_PROTECTED_PATHS` | `/api/**`, 쉼표로 구분한 Spring MVC 경로 패턴 |

정책 조회 활성화와 API 차단은 독립적인 배포 단계다. API 차단에는 해당 플랫폼 정책 활성화가
필요하다. 잘못된 버전, 최소·최신 순서 역전, 다른 플랫폼 스토어 주소는 서버 기동 시 거부한다.
설정 변경에는 Backend 재배포·재시작이 필요하다. 모든 인스턴스에 동일한 정책을 적용한다.

API 차단을 하나라도 활성화하면 보호 경로에서 플랫폼 헤더 누락·미지원 값을 426으로 거부한다.
올바른 플랫폼이라도 해당 플랫폼의 차단이 꺼져 있으면 요청을 허용한다. 차단이 켜져 있으면
버전 헤더 누락·잘못된 형식·최소 버전 미만 모두 Controller 진입 전에 426으로 거부한다.
정책 API와 공개 업데이트 내역 API(`/api/updates`)는 경로 설정과 무관하게 항상 제외하며 OPTIONS도 허용한다.
상태 코드 외 오류 구조는 기존 `ApiErrorResponse`와 동일하다.

헤더는 인증 또는 위변조 방지 수단이 아니다. 서버 검사는 정상 클라이언트의 호환성 보호를
목적으로 하며 악성 요청은 기존 인증·권한·입력 검증으로 방어한다.

## 안전한 운영 반영 순서

1. 정책 API를 먼저 배포한다. 기본 비활성이므로 기존 클라이언트는 영향받지 않는다.
2. 새 헤더와 업데이트 게이트를 포함한 앱을 배포한다. 이전 앱과 호환되는 API를 유지한다.
3. 각 지역·플랫폼의 실제 스토어 다운로드 가능 여부를 확인한다. 최신 버전만 올리고
   최소 지원 버전을 유지하면 선택 업데이트로 안내할 수 있다.
4. 호환되지 않는 API 변경이 필요할 때 최소 지원 버전을 올린다. 실제 구버전 기기에서
   필수 화면과 스토어 이동을 확인한다.
5. 구버전 API 요청도 거부해야 하면 영향을 받는 경로만 먼저 보호 대상으로 지정하고
   해당 플랫폼의 `ENFORCE_API_VERSION`을 켠다. 신규·최소·구버전과 헤더 없는 요청을 확인한다.
6. 전체 인스턴스 정책과 426 응답을 확인한 뒤 구 API 지원을 제거한다.

게이트가 없는 기존 앱에는 새 필수 화면을 원격으로 추가할 수 없다. 이 앱들은 서버 차단 시
기존 오류 화면을 보일 수 있으므로 충분한 전환 기간과 스토어 안내가 필요하다.
스토어 심사·지역 반영·단계적 출시 전에 최소 버전을 올리지 않는다.

긴급 복구 시 최소 버전을 낮추거나 API 차단을 끄고 모든 서버에 반영한다.
정책 자체를 비활성화하려면 API 차단도 함께 꺼야 한다. 앱은 복귀·업데이트 확인·재시도에서
최신 정책을 다시 받아 제한을 해제한다. 이미 적용된 DB 마이그레이션을 앱 정책만으로
되돌릴 수는 없으므로 스키마·API 호환성은 별도로 유지한다.
