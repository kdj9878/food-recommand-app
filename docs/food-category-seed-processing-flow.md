# 음식 관리와 먹방 영상 수집 흐름

음식·설명·태그·레시피의 변경 원본은 로컬 Food Studio의 시드이며, DB 반영은 새 Flyway
마이그레이션으로 수행합니다. 시드 파일 저장만으로 DB가 바뀌지는 않습니다.
배치는 DB에 등록된 음식의 영상 수집·검색 결과 관리만 담당합니다.

## 음식 반영

1. 로컬 관리 웹에서 음식 정보를 편집하고 초안을 저장합니다.
2. 신규 음식의 PNG를 생성·검토·승인합니다.
3. 변경 검토에서 시드와 신규 Flyway SQL을 확인하고 로컬 반영합니다.
4. MySQL 통합 테스트 후 develop → main PR을 생성합니다.
5. 필요한 WebP를 게시하고 CloudFront 제공 여부를 확인한 뒤 음식 등록 마이그레이션을 배포합니다.
6. Backend의 Flyway가 신규 음식·태그·레시피를 등록하거나 기존 정보를 수정·삭제합니다.

관리 웹은 운영 DB 접속이나 AWS 업로드를 수행하지 않습니다.
이미지 게시 절차는 [이미지 게시 안내](food-image-publication.md)를 따릅니다.
기존 음식 수정은 ID·좋아요·영상 연결을 보존합니다. 선택적 aiRecipe 제거는 기존 레시피 삭제를
뜻합니다. englishName은 내부 이미지 식별자이며 기존 음식에서는 바꾸지 않습니다.
DB 이미지 경로는 /assets/images/foods/{englishName}.png로 저장하고 Backend가 WebP URL로 변환합니다.

## 배치 수집

DB foods 조회 (cuisine_type, id 오름차순)
→ 요리 유형별 기존 커서에서 최대 food-limit-per-category개 선택
→ YouTube 검색
→ 기존 검색 결과 병합·중복 제거
→ 영상 ID 50개 단위 메타데이터 조회
→ 검색 결과·영상 저장
→ 검색 완료한 음식 수만큼 커서 이동

- 기본 수집 스케줄은 매일 새벽 3시입니다.
- 시작 위치는 next_index % 해당 요리 유형의 DB 음식 수입니다.
- 배열 끝에서는 처음으로 순환합니다. DB에 음식이 없으면 정상 종료합니다.
- 음식 기본 정보·태그·레시피·이미지 URL은 갱신하지 않습니다.
- 시드 파일과 이미지 저장소에 접근하지 않습니다. DB에만 있는 음식도 수집합니다.
- 검색 할당량이 부족하면 다음 음식부터 중단하며 미처리 음식의 커서는 진행하지 않습니다.
- 검색 결과는 저장했지만 메타데이터 할당량이 부족하면 영상 저장은 다음 수집으로 미뤄질 수 있습니다.
- 실행 전체는 한 트랜잭션입니다. 실패 시 DB 변경은 롤백되지만 외부 API 할당량은 복구되지 않습니다.

즉시 영상 수집이 필요하면 batch에서 다음 명령을 사용합니다.

```bash
./gradlew bootRun --args='--mukbang.collection.run-on-startup=true'
```

DB 설정, YOUTUBE_API_KEY와 수집 활성화 설정이 필요합니다. 음식 등록을 대신하는 명령은 아닙니다.

## 기존 배치에서 전환

스키마 변경은 없습니다. 기존 food_collection_cursors를 재사용합니다.
시드 배열에서 DB ID 순서로 바뀌므로 전환 직후 일부 음식의 수집 순서가 달라질 수 있습니다.
기존 배치와 음식 마이그레이션을 동시에 실행하지 않도록 수집을 중지하고 전환합니다.

1. 관리 웹 저장소에서 조회 SQL을 출력합니다. 명령은 DB에 접속하지 않습니다.

```bash
python3 server.py --catalog-audit-sql > /tmp/food-catalog-audit.sql
```

2. 조회 SQL을 검토 후 대상 DB의 읽기 세션에서 실행합니다.
   matching_rows가 0이면 미등록, 2 이상이면 식별 충돌입니다.
   1이어도 db_keys가 seed_key와 같은지 확인합니다. DB의 기존 정보는 자동으로 덮어쓰지 않습니다.
3. 미등록 음식을 배포해야 한다면 이미지 승인·WebP 게시를 확인하고 해당 식별자의 등록 SQL을 출력합니다.

```bash
python3 server.py --registration-sql <이미지-식별자> > /tmp/food-registration.sql
```

4. 출력 SQL을 검토하고 새 버전의 Flyway 파일로 추가합니다. 이미 적용된 마이그레이션은 수정하지 않습니다.
   등록 SQL은 기존 영문명 또는 음식 키가 존재하면 데이터 변경 전에 실패합니다.
   여러 음식의 출력 SQL을 합칠 때는 각 트랜잭션의 적용 범위를 검토합니다.
5. 기존 배치를 중지한 상태에서 마이그레이션과 새 배치를 배포하고 수집을 재개합니다.
   음식 추가·수정·삭제는 이후에도 관리 웹의 마이그레이션으로만 반영합니다.

출력 명령은 현재 디스크의 시드를 읽습니다. 저장하지 않은 초안이나 다른 사람의 미완료 변경이
포함되지 않았는지 확인합니다. 기존 .env나 인증 파일을 변경할 필요는 없습니다.
FOOD_IMAGE_STORAGE_TYPE, FOOD_IMAGES_S3_BUCKET과 이미지 검사 목적의 AWS_REGION은 새 배치에서 무시합니다.

## 관련 구현

- 관리 웹: recommand-food-mng-web/server.py의 migration
- 수집: batch/src/main/java/com/recommendfood/batch/service/MukbangCollectionService.java
- 대상 조회: batch/src/main/java/com/recommendfood/batch/repository/FoodRepository.java
- 배치 설정: batch/src/main/resources/application.yml
