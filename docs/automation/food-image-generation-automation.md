# 음식 이미지 생성 자동화 운영 가이드

## 목적

`seed/cuisines/*.json`에는 있지만 `assets/images/foods/`에 대응하는 PNG가 없는
신규 음식을 찾아 시각 명세, 서로 다른 전략의 후보 이미지, 사실성 평가와 선택적 보정을
거쳐 승인된 이미지만 최종 경로에 반영합니다. 이미지 파일명은 `englishName`을 사용하며,
기존 이미지는 자동으로 덮어쓰지 않습니다.

## 저장소 도구

현재 Codex 예약 작업 설정:

| 항목 | 값 |
| --- | --- |
| 이름 | 음식 이미지 생성 및 재생성 |
| 상태 | 활성 |
| 실행 환경 | 로컬 프로젝트 |
| 실행 시각 | 매일 00:30 |
| 변경 범위 | 누락 음식의 시각 명세·후보·평가 생성과 승인 PNG 반영 |
| 자동 반영 | 커밋·푸시·DB 반영 안 함 |

누락 이미지 확인:

```bash
python3 scripts/food_image_assets.py missing
```

누락 음식별 이미지 생성 프롬프트를 JSON Lines로 출력:

```bash
python3 scripts/food_image_assets.py prompts
```

누락 음식별 다중 후보 생성·검토 계획을 JSON Lines로 출력:

```bash
python3 scripts/food_image_assets.py review-plans
```

특정 음식의 시각 명세, 평가 점수, 선택 후보와 최종 이미지 일치 여부 검증:

```bash
python3 scripts/food_image_assets.py validate-review --english-name <englishName>
```

전체 음식에 대응하는 이미지의 존재 여부와 PNG 규격 검증:

```bash
python3 scripts/food_image_assets.py validate
```

`missing`, `validate`와 `validate-review`는 문제가 있으면 종료 코드 `1`을 반환합니다.
시드나 실행 환경 자체가 잘못된 경우 종료 코드 `2`를 반환합니다.

## 처리 흐름

```text
누락 음식 탐색
        ↓
음식별 visual-spec.json 생성
        ↓
승인된 로컬 참고 이미지 탐색
        ↓
서로 다른 전략으로 후보 A·B·C 생성
        ↓
후보별 사실성 점수와 실패 사유 기록
        ↓
최고 후보가 기준 미달이면 한 요소만 한 차례 보정
        ↓
원본 후보와 보정 후보 재평가
        ↓
기준을 만족한 승인 후보만 최종 경로로 복사
        ↓
검토 계약과 전체 이미지 규격 검증
```

### 시각 명세

각 음식은 `artifacts/food-image-review/{englishName}/visual-spec.json`에 다음 정보를
기록합니다.

- 실제 음식의 핵심 재료와 조리 상태
- 식별 가능한 형태, 표면 질감, 색상과 수분·광택
- 그릇, 배치, 카메라, 배경과 조명
- 반드시 포함할 요소와 포함하면 안 되는 요소
- 사실성 평가의 최소 점수와 최대 인공성 점수

시드 설명을 그대로 반복하지 않고 이미지에서 판별 가능한 특징으로 구체화합니다. 확실하지 않은
재료나 지역별 변형을 임의로 추가하지 않습니다.

### 참고 이미지

사람이 사용을 승인한 참고 이미지는 다음 로컬 경로에 둡니다.

```text
assets/images/food-references/{englishName}/
```

`review-plans`는 PNG, JPEG와 WebP 파일을 찾아 `referencePaths`에 포함합니다. 자동화는
참고 이미지마다 `subject`, `texture`, `composition` 또는 `style` 역할을 명시합니다.
승인된 로컬 참고 이미지가 없으면 인터넷에서 이미지를 임의 수집하지 않고 시각 명세만으로
후보를 생성하며, 평가 결과에 `referenceAvailable: false`를 기록합니다.

사용자가 제공한 참고 이미지는 생성 입력일 뿐 배포 에셋이 아니므로 Git에 포함하지 않습니다.
`assets/images/food-references/**`와 전체 `artifacts/` 디렉터리는 `.gitignore`로 제외됩니다.
재생성 요청에는 이식 가능한 상대 경로만 기록하고, 자동화 실행 시 해당 로컬 파일이
계속 존재하는지 다시 확인합니다. 다른 개발 환경에서는 필요한 참고 이미지를 같은 상대 경로에
별도로 준비해야 합니다.

### 후보 생성과 평가

각 음식에 대해 내장 `$imagegen`을 별도로 세 번 호출합니다. 한 요청에서 여러 결과를 만드는
방식으로 대체하지 않습니다.

| 후보 | 우선 기준 |
| --- | --- |
| A | 음식 정체성, 실제 재료와 해부학적 형태 정확성 |
| B | 자연스러운 식당 촬영, 광학적 초점과 조명 현실성 |
| C | 표면 질감, 조각별 색상과 형태의 불규칙성 |

각 후보는 `foodIdentity`, `ingredientAccuracy`, `textureRealism`, `shapeVariation`,
`lightingRealism`, `composition`, `artificiality`를 1~5점으로 평가합니다. 앞의 여섯 점수는
높을수록 좋고 `artificiality`는 낮을수록 좋습니다. 반복 패턴, 복제된 재료, 플라스틱 광택,
부정확한 재료와 비현실적인 접촉 그림자는 구체적인 실패 사유로 기록합니다.

기본 승인 기준은 앞의 여섯 항목이 각각 4점 이상이고 `artificiality`가 2점 이하인 경우입니다.
음식별 시각 명세가 더 엄격한 기준을 정의할 수 있습니다.

### 선택적 보정과 승인

후보 중 가장 높은 결과가 기준을 만족하지 않으면 가장 큰 실패 원인 하나만 선택해 한 차례
보정합니다. 보정 프롬프트는 기존 구도·조명·그릇 등 유지할 요소를 명시합니다. 보정 결과가
원본보다 나빠지면 원본을 유지하며, 두 결과 모두 기준 미달이면 최종 이미지를 만들지 않고
검토 필요 상태로 보고합니다.

평가 결과는 `artifacts/food-image-review/{englishName}/evaluation.json`에 보존합니다.
`selectedSha256`에는 선택 후보의 SHA-256을 기록합니다. 최종 이미지가 이 해시 및 로컬에
남아 있는 선택 후보와 일치해야 `validate-review`를 통과합니다.

`artifacts/food-image-review/` 아래의 시각 명세, 후보, 보정 결과와 `evaluation.json`은 모두
로컬 검토 산출물이므로 Git에서 제외합니다. 승인된 최종 음식 이미지와 재생성 요청 JSON만
Git으로 관리합니다. 후보가 정리된 뒤에도 재생성 요청의 `selectedSha256`과 최종 이미지 해시로
승인 결과의 일치 여부를 검증할 수 있습니다.

### 신규 이미지 후보 수동 승인

최종 음식 이미지가 아직 없고 자동화가 만든 특정 후보를 사람이 선택하려면 다음 명령을
사용합니다.

```bash
python3 scripts/food_image_assets.py approve-new-image \
  --english-name fried-chicken \
  --candidate a
```

`--candidate`에는 `a`, `b` 또는 `c`를 지정합니다. 명령은 다음 작업을 한 번에 수행합니다.

1. 음식이 실제 시드에 존재하는지 확인합니다.
2. `assets/images/foods/{englishName}.png`가 아직 없는지 확인합니다.
3. `visual-spec.json`의 승인 기준과 해당 후보의 평가 점수를 확인합니다.
4. 후보의 `reasons`, PNG 형식, 941×1672 크기와 RGB/RGBA 형식을 확인합니다.
5. `evaluation.json`에 `selected`, `selectedSha256`과 `humanApproval`을 기록합니다.
6. 후보를 최종 이미지 경로에 복사하고 전체 검토 계약을 다시 검증합니다.

후보의 사실성 점수가 기준 미달이거나 최종 이미지가 이미 있으면 파일을 변경하지 않고
실패합니다. 기존 이미지가 있는 음식에는 이 명령을 사용하지 않고
`request-regeneration`과 `approve-regeneration` 흐름을 사용합니다.

예를 들어 후보 B를 선택하려면 다음과 같이 실행합니다.

```bash
python3 scripts/food_image_assets.py approve-new-image \
  --english-name japchae \
  --candidate b
```

## 이미지 계약

| 항목 | 값 |
| --- | --- |
| 파일 경로 | `assets/images/foods/{englishName}.png` |
| 파일 형식 | PNG RGB 또는 RGBA |
| 크기 | 941×1672 |
| 구도 | 9:16 세로형, 중앙의 단일 음식, 그릇 전체 노출 |
| 제외 요소 | 텍스트, 로고, 워터마크, 사람, 손 |

생성 모델의 원본 비율이나 크기가 다르면 자르기보다 세로 구도를 유지한 리사이즈를 우선하고,
필요한 경우 중앙 크롭 후 정확히 941×1672로 저장합니다. 육안 검수에서 음식의 정체성,
재료, 그릇 잘림과 기존 에셋과의 스타일 일관성을 확인합니다.

## Codex 예약 작업 프롬프트

로컬 프로젝트에서 독립 실행되는 예약 작업은 다음 계약을 따릅니다.

1. `$imagegen`을 사용합니다.
2. `python3 scripts/food_image_assets.py review-plans`를 실행합니다.
3. 출력이 없으면 파일을 변경하지 않고 누락 이미지가 없다고 보고합니다.
4. 각 계획에 `visual-spec.json`을 먼저 만들고 승인된 `referencePaths`의 역할을 지정합니다.
5. 후보 A·B·C를 각각 별도의 이미지 생성 요청으로 만들고 검토 디렉터리에 저장합니다.
6. 사실성 점수와 실패 사유를 기록하고, 필요한 경우 최고 후보의 가장 큰 문제 하나만 한 차례
   보정한 뒤 원본과 다시 비교합니다.
7. 승인 기준을 만족한 후보만 최종 경로에 복사하고 `evaluation.json`에 선택 근거와
   `selectedSha256`을 기록합니다.
8. 기존 최종 파일은 어떤 경우에도 덮어쓰지 않습니다.
9. 음식마다 `python3 scripts/food_image_assets.py validate-review --english-name <englishName>`을
   실행한 뒤 `python3 scripts/food_image_assets.py validate`와
   `python3 -m unittest discover -s scripts/tests -p 'test_*.py'`를 실행합니다.
   검증된 신규 음식에는 `python3 scripts/inspect_food_image.py --english-name <englishName>`으로
   AWS 요청 없는 게시 계획도 확인합니다.
10. 로컬 후보와 평가 파일, 승인된 최종 이미지, 실패 또는 사람 검토가 필요한 항목을 보고하고,
    커밋이나 운영 반영은 수행하지 않습니다.

## 기존 이미지 재생성 요청

참고 이미지 없이 생성됐거나 품질 개선이 필요한 기존 이미지는
`seed/food-image-regeneration-requests.json`에서 요청 이력을 관리합니다. 요청 등록만으로
기존 이미지를 교체하지 않으며, 후보 검토 후 사람이 명시적으로 승인해야 합니다.

```text
REQUESTED
    ↓ 자동화가 현재 이미지와 후보 A·B·C 비교 평가
CANDIDATES_READY
    ↓ 사람이 approve-regeneration 실행
APPROVED
    ↓ 다음 자동화 실행에서 해시 검증 후 교체
COMPLETED
```

필요하면 완료 전에 `CANCELLED`로 취소할 수 있습니다. 후보가 기준을 만족하지 못하면
`REVIEW_REQUIRED` 상태로 유지하고 최종 이미지는 변경하지 않습니다.

### 요청 등록

참고 이미지와 개선 지시를 함께 등록:

```bash
python3 scripts/food_image_assets.py request-regeneration \
  --english-name fried-chicken \
  --reason "튀김옷이 인공적으로 보임" \
  --reference assets/images/food-references/fried-chicken/subject.png \
  --instruction "거칠고 불규칙한 크런치 튀김옷 표현" \
  --instruction "닭 부위별 크기와 형태 차이 강조"
```

참고 이미지 없이 시각 지시만 등록:

```bash
python3 scripts/food_image_assets.py request-regeneration \
  --english-name japchae \
  --reason "당면이 파스타처럼 표현됨" \
  --instruction "투명하고 가는 고구마 당면으로 표현" \
  --instruction "시금치, 당근, 표고버섯을 명확히 구분"
```

`--reference`와 `--instruction`은 여러 번 사용할 수 있습니다. 참고 이미지는 프로젝트 내부의
PNG, JPEG 또는 WebP만 허용합니다. 등록 시 다음 항목을 검증합니다.

- 실제 시드에 존재하는 `englishName`
- 기존 최종 이미지의 존재 여부
- 참고 이미지 경로와 파일 형식
- 같은 음식의 활성 요청 중복 여부
- 등록 시점 최종 이미지의 SHA-256

기존 이미지가 없는 음식은 재생성 요청이 아니라 신규 이미지 자동화 대상으로 처리합니다.

### 요청 조회

전체 요청 조회:

```bash
python3 scripts/food_image_assets.py list-regeneration-requests
```

특정 음식의 요청 이력 조회:

```bash
python3 scripts/food_image_assets.py list-regeneration-requests \
  --english-name fried-chicken
```

각 요청은 JSON Lines로 출력됩니다.

### 후보 승인

자동화 실행 결과에서 `CANDIDATES_READY` 상태와 `evaluation.json`을 검토한 뒤 승인합니다.

```bash
python3 scripts/food_image_assets.py approve-regeneration \
  --english-name fried-chicken
```

승인 명령은 다음 조건을 다시 검사합니다.

- 현재 이미지가 요청 등록 이후 변경되지 않았는지 확인
- `current`와 후보 A·B·C 평가가 모두 존재하는지 확인
- 선택 후보가 사실성 승인 기준을 만족하는지 확인
- 선택 후보가 현재 이미지보다 종합 점수 2점 이상 개선됐는지 확인
- 선택 후보 PNG와 `selectedSha256`이 일치하는지 확인

승인은 최종 파일을 즉시 바꾸지 않습니다. 상태만 `APPROVED`로 변경하고 다음 예약 실행에서
`apply-regeneration`이 같은 검증을 반복한 뒤 교체합니다.

### 요청 취소

```bash
python3 scripts/food_image_assets.py cancel-regeneration \
  --english-name fried-chicken
```

활성 요청을 `CANCELLED`로 변경하며 기존 이미지와 로컬 후보 파일은 건드리지 않습니다.

### 자동화 내부 명령

다음 명령은 일반적으로 예약 작업이 사용합니다.

재생성 또는 승인 적용 계획 출력:

```bash
python3 scripts/food_image_assets.py regeneration-plans
```

후보 평가가 완료됐음을 기록:

```bash
python3 scripts/food_image_assets.py mark-regeneration-ready \
  --english-name fried-chicken
```

모든 새 후보가 기준 미달일 때 사람 검토 필요 상태 기록:

```bash
python3 scripts/food_image_assets.py mark-regeneration-review-required \
  --english-name fried-chicken \
  --reason "새 후보가 현재 이미지보다 충분히 개선되지 않음"
```

승인된 후보를 최종 이미지에 적용:

```bash
python3 scripts/food_image_assets.py apply-regeneration \
  --english-name fried-chicken
```

`apply-regeneration`은 `APPROVED` 상태에서만 실행되며 현재 이미지 해시, 평가, 선택 후보 해시와
PNG 규격을 다시 검사합니다. 성공하면 상태를 `COMPLETED`로 바꾸고 최종 이미지 해시를 기록합니다.
이는 로컬 적용 완료 상태입니다. S3 게시 완료는 별도 도구의 `verified` 결과로 확인합니다.
적용 후 `python3 scripts/inspect_food_image.py --english-name <englishName> --request-id <requestId>`로
승인 이력과 최종 해시가 일치하는지 확인하고, 명시적 게시 실행은 [승인 이미지 S3 게시](../food-image-publication.md)를 따릅니다.
예약 작업은 `approve-regeneration`을 대신 실행하지 않습니다.

### 재생성 검토 산출물

요청별 산출물 경로:

```text
artifacts/food-image-review/{englishName}/regeneration-{requestId}/
```

평가에는 현재 이미지를 `current` 후보로 포함해야 합니다. `artifacts/`와 사용자 참고 이미지는
Git에서 제외되며, 요청 JSON과 교체된 최종 이미지만 Git 검토 대상입니다.

예약 작업은 로컬 체크아웃을 직접 변경하므로 실행 전에 작업 트리가 깨끗한지 확인하고,
생성 결과를 사람이 검수한 후 커밋합니다. 이미지 생성이 필요한 실행에서는 Codex 데스크톱 앱과
컴퓨터가 켜져 있어야 합니다.

## 검수 체크리스트

- 음식명과 실제 표현된 음식이 일치하는지 확인
- 설명에 없는 다른 음식이나 핵심 재료가 섞이지 않았는지 확인
- 접시 또는 그릇이 프레임 밖으로 잘리지 않았는지 확인
- 글자, 로고, 워터마크, 사람 또는 손이 없는지 확인
- 기존 음식 이미지와 밝기, 배경과 카메라 각도가 지나치게 다르지 않은지 확인
- 후보 간 반복되는 재료 모양이나 표면 패턴이 없는지 확인
- 선택 후보가 시각 명세의 모든 점수 기준을 만족하는지 확인
- 보정 결과가 원본 후보보다 실제로 개선됐는지 확인
- 최종 파일이 `evaluation.json`의 `selected` 후보와 일치하는지 확인
- `artifacts/`와 사용자 참고 이미지가 Git 변경 목록에 포함되지 않았는지 확인
- `git diff --stat`과 새 파일 목록을 확인한 뒤 반영
