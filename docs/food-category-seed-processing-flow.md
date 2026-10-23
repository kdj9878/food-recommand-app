# 음식 카테고리 시드 추가 및 반영 흐름

이 문서는 `seed/cuisines/*.json`에 음식을 추가하거나 기존 음식 정보를 수정했을 때,
배치가 데이터를 선택하고 데이터베이스에 반영하는 흐름을 설명합니다.

## 핵심 요약

- 시드 파일을 저장하는 것만으로는 데이터베이스에 즉시 반영되지 않습니다.
- `mukbangVideoCollectionJob`이 실행되어 해당 음식이 수집 대상으로 선택되어야 반영됩니다.
- 배치는 요리 유형별 커서 위치부터 한 번에 최대 `food-limit-per-category`개를 순서대로 선택합니다.
- 새 음식의 실제 반영 시점은 추가 위치, 기존 커서와 실행당 선택 개수에 따라 달라집니다.
- 선택된 음식은 YouTube 검색 결과와 함께 `foods`, `mukbang_search_results`,
  `mukbang_videos` 등에 갱신 또는 삽입됩니다.

## 시드 데이터 형식

요리 유형마다 하나의 파일을 사용하며 음식은 해당 파일의 `foods` 배열에 추가합니다.
파일명은 `cuisineType`을 소문자로 변환한 값과 일치해야 합니다. 예를 들어 `KR`은 `kr.json`입니다.

```json
{
    "cuisineType": "KR",
    "foods": [
      {
        "name": "김치찌개",
        "englishName": "kimchi-jjigae",
        "category": "SOUP",
        "tags": ["SPICY", "HOT_SOUP", "PORK"],
        "shortDescription": "음식 목록에 표시할 짧은 설명",
        "description": "음식 상세 화면에 표시할 설명",
        "aiRecipe": {
          "summary": "레시피 요약",
          "serving": "2인분",
          "cookingTimeMinutes": 25,
          "difficulty": "EASY",
          "sourceType": "CODEX_JSON",
          "ingredients": [{"name": "재료", "amount": "분량"}],
          "steps": ["조리 단계"]
        }
      }
    ]
}
```

필드의 용도는 다음과 같습니다.

| 필드 | 용도 |
| --- | --- |
| `cuisineType` | 요리 유형 코드. 음식 선택 커서도 이 값을 기준으로 관리 |
| `name` | 음식명. 기존 음식 조회와 YouTube 검색어 생성에 사용 |
| `englishName` | 이미지 파일명과 이미지 URL 생성에 사용 |
| `category` | 음식 카테고리 코드 |
| `tags` | 추천 및 검색에 사용하는 태그 목록 |
| `shortDescription` | 음식의 짧은 설명 |
| `description` | 음식의 상세 설명 |
| `aiRecipe` | 선택적인 AI 레시피. 생략하면 기존 DB 레시피를 변경하지 않음 |

이미지 URL은 `englishName`을 이용해 `/assets/images/foods/{englishName}.png` 형태로 생성됩니다.
시드 추가 자체가 이미지 파일을 만들지는 않습니다. 활성화된 `음식 이미지 생성 및 재생성` 예약 작업은
누락 이미지를 매일 탐색하여 시각 명세, 후보 3장과 사실성 평가를 만든 뒤 승인 기준을 충족한
이미지만 해당 경로에 저장합니다. 세부 계약은
[음식 이미지 생성 자동화 운영 가이드](automation/food-image-generation-automation.md)를 따릅니다.

AI 레시피도 함께 반영하려면 해당 음식 객체에 `aiRecipe`를 추가합니다.

## 전체 처리 흐름

```text
seed/cuisines/{cuisineType}.json 수정
        ↓
mukbangVideoCollectionJob 실행
        ↓
설정 검증 및 요리 유형별 시드 파일 로드
        ↓
요리 유형별 커서에서 수집 대상 음식 선택
        ↓
선택된 음식별 YouTube 검색
        ↓
새 검색 결과와 기존 검색 이력 병합
        ↓
영상 ID를 최대 50개씩 나누어 메타데이터 조회
        ↓
음식·AI 레시피·검색 결과·먹방 영상 upsert
        ↓
정상 처리된 음식 수만큼 요리 유형별 커서 이동
```

### 1. 배치 실행

기본 설정에서는 매일 새벽 3시에 `mukbangVideoCollectionJob`이 실행됩니다.
시드 변경 자체는 배치를 실행하지 않습니다.

변경 내용을 바로 확인하려면 다음과 같이 기동 시 한 번 실행할 수 있습니다.

```bash
cd batch
./gradlew bootRun --args='--mukbang.collection.run-on-startup=true'
```

이때 DB 접속 정보와 `YOUTUBE_API_KEY`가 필요하며 `mukbang.collection.enabled`가
활성화되어 있어야 합니다.

### 2. 시드 로드

배치는 `seed/cuisines/` 아래의 `.json` 파일을 파일명 순서로 모두 읽습니다.
현재 파일은 `kr.json`, `jp.json`, `cn.json`, `west.json`, `sea.json`, `mx.json`입니다.

디렉터리나 JSON 파일이 없거나 JSON 변환에 실패하면 Job이 실패합니다. 파일명과
`cuisineType`이 다르거나, 음식 키·`englishName`이 중복되어도 실패합니다. 파일명과
`cuisineType`의 일치 규칙으로 하나의 디렉터리에 같은 요리 유형을 두 번 정의할 수 없습니다.

### 3. 커서 기반 음식 선택

각 `cuisineType`마다 `food_collection_cursors.next_index`를 조회합니다. 커서가 없으면
0으로 새로 생성합니다. 시작 위치는 다음과 같이 계산합니다.

```text
시작 위치 = next_index % 해당 요리 유형의 음식 수
선택 개수 = min(food-limit-per-category, 해당 요리 유형의 음식 수)
```

시작 위치부터 `foods` 배열 순서대로 선택하며 배열 끝에 도달하면 처음으로 순환합니다.
기본 `food-limit-per-category`는 5입니다.

예를 들어 음식이 12개이고 `next_index`가 5라면 인덱스 5부터 5개를 선택합니다.
새 음식을 배열 끝에 추가했다면 커서가 그 위치에 도달하는 실행에서 처음 처리됩니다.

> 시드 배열 중간에 음식을 삽입하거나 기존 순서를 변경하면 기존 DB 커서가 가리키는 음식도
> 달라집니다. 운영 중에는 특별한 이유가 없다면 새 음식을 해당 `foods` 배열 끝에 추가하는 편이
> 처리 순서를 예측하기 쉽습니다.

### 4. YouTube 검색과 검색 결과 병합

선택된 음식이 DB에 아직 없으면 먼저 설정된 이미지 저장소를 확인합니다.
`FOOD_IMAGE_STORAGE_TYPE=local`은 기존 이미지 디렉터리의 PNG 파일,
`s3`는 `assets/images/foods/{englishName-slug}.png` 키의 `HeadObject` 결과를 사용합니다.
이미지가 없는 신규 음식은 YouTube 검색과 음식·AI 레시피·검색 결과·영상 데이터
반영을 모두 건너뜁니다. 이때 커서는 진행되며, 다음 순환에서 이미지 존재 여부를 다시 확인합니다.

S3에서는 `404`만 이미지 누락입니다. 권한·통신 오류는 수집 Job을 실패시키고 DB 변경과 커서 이동을
롤백합니다. 기존 음식은 이미지 저장소를 조회하지 않습니다. 설정은 [Batch 이미지 저장소](../batch/README.md#이미지-저장소)를 참고합니다.

선택된 각 음식에 대해 기본적으로 `{food} 먹방` 검색어를 만들고 YouTube
`search.list`를 호출합니다. 새 영상 ID를 앞에 두고 기존 `mukbang_search_results`의
영상 ID를 뒤에 합치며 중복은 제거합니다.

실행별 YouTube quota가 부족하면 아직 검색하지 않은 음식부터 처리를 중단합니다.
이 음식들은 처리 완료 목록에 포함되지 않으며 커서 이동에도 반영되지 않습니다.

### 5. 음식과 영상 데이터 반영

음식은 `(cuisine_type, category, name)` 조합으로 조회합니다.

- 기존 음식이 없으면 `foods`에 새로 생성합니다.
- 기존 음식이 있으면 `englishName`, 요리 유형, 설명, 이미지 URL과 태그를 시드 값으로 갱신합니다.
- 음식의 `aiRecipe`가 있으면 AI 레시피를 갱신하거나 생성합니다.
- 조회한 영상 메타데이터는 음식별 `mukbang_videos`에 갱신하거나 생성합니다.
- 검색 결과 순서는 `mukbang_search_results`에 갱신하거나 생성합니다.

`aiRecipe`가 없으면 음식과 영상은 정상 반영되지만 기존 AI 레시피는 변경하지 않습니다.

### 6. 커서 이동과 트랜잭션

YouTube 검색까지 정상 처리된 음식 수만큼 각 요리 유형의 커서를 이동합니다.
`MukbangCollectionService.collect()` 전체가 하나의 트랜잭션이므로 처리 중 예외가 발생하면
해당 실행의 DB 변경은 롤백됩니다.

외부 YouTube API 호출 자체는 롤백할 수 없으므로 실패한 실행에서도 이미 사용한 quota는 복구되지 않습니다.

## 변경 유형별 결과

| 변경 | 선택된 실행에서의 결과 |
| --- | --- |
| 새 음식 추가 | `foods` 생성 후 검색 결과와 먹방 영상 연결 |
| 설명 또는 태그 수정 | 기존 음식의 시드 관리 필드 갱신 |
| `englishName` 수정 | DB 영문명과 이미지 URL 갱신 |
| AI 레시피 항목 추가 또는 수정 | 해당 음식의 AI 레시피 갱신 또는 생성 |
| 음식 순서 변경 | 기존 커서의 실질적인 다음 대상이 달라질 수 있음 |
| 음식 삭제 | 시드에서 더 이상 선택되지 않지만 기존 DB 행은 자동 삭제되지 않음 |

## 추가 후 확인 체크리스트

1. 올바른 `cuisineType`의 `foods` 배열에 음식을 추가했는지 확인합니다.
2. `name`, `englishName`, `category`, 설명과 `tags`가 비어 있지 않은지 확인합니다.
3. 자동화가 만든 `artifacts/food-image-review/{englishName}/visual-spec.json`과
   `evaluation.json`을 검토하고 최종 이미지가 승인 후보와 일치하는지 확인합니다.
4. AI 레시피가 필요하면 같은 음식 객체에 `aiRecipe`를 추가했는지 확인합니다.
5. 배치를 실행하고 `selectedFoods`, `upsertedVideos`, quota 로그를 확인합니다.
6. 이번 실행에서 선택되지 않았다면 해당 요리 유형의 커서와 시드 내 추가 위치를 확인합니다.
7. `foods`, `mukbang_search_results`, `mukbang_videos`의 반영 결과를 확인합니다.

## 관련 코드 및 설정

- 배치 설정: `batch/src/main/resources/application.yml`
- Job 및 Step: `batch/src/main/java/com/recommendfood/batch/config/MukbangVideoCollectionBatchConfig.java`
- 스케줄 실행: `batch/src/main/java/com/recommendfood/batch/config/MukbangVideoCollectionScheduler.java`
- 기동 시 실행: `batch/src/main/java/com/recommendfood/batch/config/MukbangVideoCollectionStartupRunner.java`
- 시드 선택과 DB 반영: `batch/src/main/java/com/recommendfood/batch/service/MukbangCollectionService.java`
