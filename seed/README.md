# 음식 시드 관리

`cuisines/` 아래에서 요리 유형별 음식 기본 정보와 선택적인 AI 레시피를 함께 관리합니다.

전체 음식은 **[음식 카탈로그](FOOD_CATALOG.md)**에서 요리 유형별로 한눈에 확인할 수 있습니다.
카탈로그에는 전체 음식 이름, 카테고리, 로컬 PNG와 AI 레시피 유무가 표시됩니다.
JSON 또는 이미지 변경 후 저장소 루트에서 갱신합니다.

```bash
python3 scripts/build_food_catalog.py
python3 scripts/build_food_catalog.py --check
```

`--check`는 파일을 수정하지 않고 최신성을 검사하며, 갱신이 필요하면 종료 코드 1을 반환합니다.

- 파일명은 `cuisineType`의 소문자 값과 일치해야 합니다. 예: `KR` → `kr.json`
- 새 음식은 해당 파일의 `foods` 배열 끝에 추가합니다. 중간 삽입이나 순서 변경은 배치 커서의 다음 대상에 영향을 줍니다.
- AI 레시피가 필요한 음식은 같은 객체에 `aiRecipe`를 추가합니다.
- `name`, `englishName`, `category`는 필수이며 음식 키와 `englishName`은 전체 파일에서 중복될 수 없습니다.
- 신규 음식 이미지는 예약 작업이 시각 명세와 후보 3장을 만든 뒤 사실성 평가를 통과한 후보만
  `assets/images/foods/{englishName}.png`에 저장합니다. 기존 이미지는 자동으로 덮어쓰지 않습니다.
- 기존 이미지 재생성 요청은 `food-image-regeneration-requests.json`에 기록하며, 후보 검토 후
  `approve-regeneration` 명령으로 승인해야 예약 작업이 이미지를 교체합니다.
- 최종 이미지가 아직 없는 신규 음식의 특정 후보는 `approve-new-image` 명령의
  `--english-name`과 `--candidate` 옵션으로 수동 승인할 수 있습니다.
- 사용자가 제공한 음식 참고 이미지는 `assets/images/food-references/`에 로컬로 보관하며
  Git에는 포함하지 않습니다.

관련 문서:

- [음식 카테고리 시드 추가 및 반영 흐름](../docs/food-category-seed-processing-flow.md)
- [음식 레시피 생성 자동화 운영 가이드](../docs/automation/food-ai-recipe-seed-automation.md)
- [음식 이미지 생성 자동화 운영 가이드](../docs/automation/food-image-generation-automation.md)

## 임시 개인정보 동의 문서

로그인 전 개인정보 동의 화면을 로컬에서 확인할 때
`privacy-consent-documents.sql`을 개발 MySQL 데이터베이스에 수동 실행합니다.

```bash
mysql -h localhost -u <사용자> -p <개발_DB> < seed/privacy-consent-documents.sql
```

- 서비스 이용약관 동의와 개인정보 처리방침 확인: 필수
- 검색·행동 이력, 맞춤형 광고, 오류·진단 데이터: 선택
- 개발용 필수 문서: 기존 회원 확인 대상
- 선택 문서: 기존 회원 확인 대상 아님
- 같은 유형·버전이 이미 있으면 삽입 생략
- 고정 UUID는 Hibernate의 MySQL `BINARY(16)` 매핑 기준
- URL과 해시는 UI 연동 확인용 임시 값이며 운영 환경 적용 금지
