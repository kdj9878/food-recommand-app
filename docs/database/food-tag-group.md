# 음식 태그 분류 컬럼

`V13__add_food_tag_group.sql`은 `food_tag_options`에 `group_code VARCHAR(32) NOT NULL DEFAULT 'OTHER'`를 추가한다.
기존 태그의 코드·이름·음식 연결은 유지하고 알려진 태그만 주재료·식사 특징·조리 방식 등으로 분류한다.
초기 목록에 없는 태그는 OTHER로 유지한다. 이후 분류는 코드에서 추론하지 않고 이 컬럼의 값을 사용한다.

허용 분류는 INGREDIENT, MEAL_CHARACTERISTICS, COOKING_METHOD, FLAVOR,
TEXTURE_TEMPERATURE, FOOD_FORM, SAUCE, DINING_CONTEXT, OTHER다.
CHECK 제약은 대소문자를 구분하여 잘못된 코드·소문자 입력을 거부한다. NULL도 허용하지 않는다.
JPA는 이 VARCHAR 컬럼을 `FoodTagGroup` 문자열 enum으로 매핑한다.

## 적용 순서

1. 현재 태그 옵션과 관련 음식 연결을 백업하고 V13을 검토한다. 기존 V1~V12는 수정하지 않는다.
2. MySQL 8.4에서 V13을 적용하고 알려진 태그 분류와 기존 코드·이름·음식 연결의 보존을 확인한다.
3. 새 Backend를 배포하여 `/api/foods/search-options`의 `tags[].groupCode`를 제공한다.
4. 관리 웹의 작업·PR 절차를 완료한 뒤 DB 태그 목록을 새로고침한다. 구버전 캐시를 분류 원본으로 사용하지 않는다.
5. 태그 관리에서 분류를 선택·수정하고 변경 검토 후 새 데이터 마이그레이션으로 반영한다.

운영의 Hibernate 설정은 `ddl-auto=validate`다. 애플리케이션이 컬럼을 자동 추가한다고 가정하지 않는다.
관리 웹은 DB를 직접 변경하지 않으며 분류 수정도 기존 코드·이름·분류를 검사하는 SQL을 새 버전으로 생성한다.
다른 작업이 분류를 먼저 바꿨다면 SQL 실행을 중단하여 외부 변경을 덮어쓰지 않는다.

분류 조회는 전체 옵션을 기본 키 코드 순으로 읽는 작은 테이블 조회다. 분류별 DB 검색·정렬을 추가하지 않아
별도 인덱스는 추가하지 않는다. ALTER TABLE과 CHECK 검증에는 메타데이터 잠금이 필요하므로 운영 적용 시
활성 연결·트랜잭션을 확인한다. DDL은 MySQL에서 암묵적 커밋되므로 실패 시 단순 트랜잭션 롤백을 가정하지 않는다.

## 검증

Backend의 Testcontainers MySQL 8.4 테스트는 분류별 초기화, 기본 OTHER, 잘못된 분류·소문자·NULL 거부,
기존 태그 이름·음식 연결 보존을 검증한다. Repository 테스트는 DB 분류가 태그 코드보다 우선함을 확인한다.
관리 웹의 MySQL 테스트는 분류 등록·이동·기존 이름 수정 호환과 원본 분류 변경 시 갱신 거부를 확인한다.
