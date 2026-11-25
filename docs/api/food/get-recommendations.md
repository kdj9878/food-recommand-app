# 음식 추천 목록 조회

```http
GET /api/foods/recommendations?limit=10&cuisineTypeCodes=KR&categoryCodes=NOODLE
```

인증은 선택 사항이다.

추천 노출 기록 시에는 철회와 같은 회원 행 잠금을 획득해 최신 동의를 재확인한다.
동시 철회가 먼저 완료됐으면 추천 노출 ID를 발급하지 않으며, 노출 저장이 먼저 완료됐으면
철회가 해당 이력도 삭제한 뒤 완료된다.

- `Authorization: Bearer {accessToken}` 헤더가 있고 현재 정책의 이력 활용에 동의한
  회원이면 검색 선호도 점수로 후보를 재정렬해 개인화 추천을 반환한다.
- 인증 회원이 이력 활용에 동의하지 않았거나 이전 정책에만 동의했다면 선호도 저장소를
  조회하지 않고 공통 추천을 반환한다.
- 인증 헤더가 없으면 조건에 맞는 음식 중 기존 무작위 목록을 반환한다.
- 인증 헤더가 전달됐지만 토큰이 유효하지 않으면 인증 오류를 반환한다.

## Query parameters

| 이름 | 타입 | 필수 | 기본값 | 설명 |
| --- | --- | --- | --- | --- |
| `limit` | integer | 아니요 | `10` | 1 이상 10 이하 |
| `cuisineTypeCodes` | string[] | 아니요 | 없음 | 요리 유형 코드 집합 |
| `categoryCodes` | string[] | 아니요 | 없음 | 카테고리 코드 집합 |
| `excludedFoodIds` | integer[] | 아니요 | 없음 | 최근 추천에서 우선 제외할 음식 ID 집합, 양수 최대 30개. 개수 부족 시 보충 가능 |

집합 파라미터는 반복 파라미터 또는 Spring이 변환할 수 있는 쉼표 구분 형식으로 전달할 수 있다.

## 성공 응답

표준 음식 경로의 `imageUrl`은 항상 `/assets/images/foods/webp-v1/<slug>.webp`로 반환된다.
PNG는 로컬 원본 식별 경로이며 CloudFront의 PNG 파일을 요청하지 않는다.

`200 OK`

아래는 `FOOD_IMAGES_BASE_URL=https://images.example.com` 설정 예시다. 상대 `imageUrl`에 HTTPS origin을
결합한다. 예: `https://images.example.com/assets/images/foods/webp-v1/banquet-noodles.webp`.
인증 여부와 추천 유형에 관계없이 같은 규칙을 사용하고 기존 HTTP(S) 절대 URL은 보존한다.

```json
[
  {
    "id": "1",
    "cuisineType": "KR",
    "category": "NOODLE",
    "name": "잔치국수",
    "shortDescription": "따뜻한 멸치 육수의 국수",
    "imageUrl": "https://images.example.com/assets/images/foods/webp-v1/banquet-noodles.webp"
  }
]
```

조건에 맞는 음식이 없으면 빈 배열을 반환한다.

`excludedFoodIds`는 공통·개인화 추천 모두에서 최근 음식의 우선 제외 조건으로 사용한다.
제외 개수만큼 추가 후보를 조회한 뒤 최근 목록에 없는 음식을 먼저 배치하고,
`limit`개를 채우기 어려울 때만 최근 음식을 포함한다. 각 그룹 안에서는 기존 추천 순서를 유지한다.
요리 유형·카테고리 조건에 맞는 전체 음식이 `limit`개 이상이면 `limit`개를 반환하고,
미만이면 해당 음식을 전부 반환한다. 노출 ID는 보충 후 최종 목록을 기준으로 생성한다.

인증된 추천 결과가 비어 있지 않으면 응답 헤더에 다음 식별자를 포함한다.

```http
X-Recommendation-Exposure-Id: 9f1683a4-0ca2-4fa0-a6dd-127adbb648df
```

클라이언트는 추천 결과에서 음식을 선택할 때 이 값을 추천 선택 이벤트 API에 전달한다.
비인증·미동의 공통 추천 또는 빈 결과에는 이 헤더가 없다.
개인화 추천을 계산한 뒤 동의가 철회된 경우에도 노출 저장 시 서버가 동의를 다시
확인하므로 이 헤더를 발급하지 않는다.

개인화 추천은 최종 반환 개수보다 넓은 무작위 후보군을 대상으로 검색 선호도 점수를
계산한다. 점수 내림차순으로 정렬하며, 동점이면 음식 ID 오름차순으로 반환한다.

개인화 기능이 운영 설정으로 비활성화됐거나 검색 선호도 점수 계산에 실패한 경우에는
이미 조회한 무작위 후보를 반환한다. fallback 여부는 응답 형식을 변경하지 않는다.
상세 기준은 [검색 이력 기반 추천 운영 정책](../../mvp/food-search-history/recommendation-operation-policy.md)을 따른다.

추천 유형별 동의 및 데이터 접근 기준은
[이력 활용 동의와 추천 운영 정책](../../privacy/history-usage-consent-policy.md)을 따른다.

## 실패 응답

| 상태 | 발생 조건 |
| --- | --- |
| `400 Bad Request` | `limit`이 1 미만 또는 10 초과 |
| `400 Bad Request` | `limit`을 정수로 변환할 수 없거나 집합 파라미터를 바인딩할 수 없음 |
| `400 Bad Request` | 제외 음식 ID가 양수가 아니거나 정수 변환 불가 또는 집합 크기가 30개 초과 |
| `401 Unauthorized` | 전달된 인증 토큰이 유효하지 않음 |
| `500 Internal Server Error` | 처리되지 않은 추천 조회 오류 |

파라미터 검증 실패는 공통 오류 형식을 사용하며 `fields`는 일반적으로 빈 배열이다.
