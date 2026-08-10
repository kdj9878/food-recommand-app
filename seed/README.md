# 음식 시드 관리

`cuisines/` 아래에서 요리 유형별 음식 기본 정보와 선택적인 AI 레시피를 함께 관리합니다.

- 파일명은 `cuisineType`의 소문자 값과 일치해야 합니다. 예: `KR` → `kr.json`
- 새 음식은 해당 파일의 `foods` 배열 끝에 추가합니다. 중간 삽입이나 순서 변경은 배치 커서의 다음 대상에 영향을 줍니다.
- AI 레시피가 필요한 음식은 같은 객체에 `aiRecipe`를 추가합니다.
- `name`, `englishName`, `category`는 필수이며 음식 키와 `englishName`은 전체 파일에서 중복될 수 없습니다.

관련 문서:

- [음식 카테고리 시드 추가 및 반영 흐름](../docs/food-category-seed-processing-flow.md)
- [음식 레시피 생성 자동화 운영 가이드](../docs/automation/food-ai-recipe-seed-automation.md)
