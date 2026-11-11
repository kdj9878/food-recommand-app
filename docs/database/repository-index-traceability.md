# Repository 인덱스 추적성

## 목적

검색 이력 외 테이블의 주요 Repository 조회·삭제 조건과 이를 지원하는 JPA 엔티티
인덱스·유일성 제약을 연결한다. 검색 이력 테이블은
[검색 이력 Repository 인덱스 추적성](../mvp/food-search-history/repository-index-traceability.md)에서
별도로 관리한다.

아래 이름은 `@Table(indexes)`, `@Table(uniqueConstraints)`, `@Column(unique)`을
기준으로 한다. 엔티티 매핑은 인덱스 사용을 보장하지 않으므로 운영 반영 전 실제 데이터로
`EXPLAIN`을 확인해야 한다. 운영 프로파일의 `ddl-auto=validate`는 인덱스를 생성하지 않으므로
신규 인덱스는 운영 스키마 변경 절차로 별도 반영한다.

## 서비스 업데이트

| Repository 작업 | 주요 조건과 정렬 | 지원 인덱스·제약 |
| --- | --- | --- |
| `UpdateRepository.findPublished`, `findBefore` | `published_at <= asOf`, 후속 페이지는 `(published_at, id)` 미만, 두 컬럼 DESC 정렬 | `idx_service_update_published (published_at, id)` 역방향 순회 |
| 변경 설명 일괄 조회 | `update_id IN (...)`, `change_order` 순서 | `service_update_changes` PK `(update_id, change_order)` |

V10에서 처음 생성하는 테이블로 기존 인덱스와 중복되지 않는다. 상세 설명은 페이지 조회 후
최대 50개 부모 단위로 batch fetch하여 컬렉션 fetch join으로 인한 메모리 페이지 처리를 피한다.
실제 데이터 증가 시 두 페이지 조회의 `EXPLAIN`으로 인덱스 선택과 정렬 비용을 확인한다.

## 음식과 상세 콘텐츠

| Repository 작업 | 주요 조건과 정렬 | 지원 인덱스·제약 |
| --- | --- | --- |
| `FoodRepository.findRandomFoodsByCuisineTypeIn` | `cuisine_type`, 무작위 정렬 | `idx_food_cuisine_type_id`로 필터 지원, `RAND()`는 별도 정렬 |
| `FoodRepository.findRandomFoodsByCategoryIn` | `category`, 무작위 정렬 | `idx_food_category_id`로 필터 지원, `RAND()`는 별도 정렬 |
| `FoodRepository.findRandomFoodsByCuisineTypeInAndCategoryIn` | `cuisine_type`, `category`, 무작위 정렬 | `idx_food_cuisine_type_category_id`로 필터 지원, `RAND()`는 별도 정렬 |
| 개인화 후보 개수·ID 구간 조회 | 선택적 `cuisine_type`, `category`, `id` 정렬 | 필터 조합에 따라 `idx_food_cuisine_type_id`, `idx_food_category_id`, `idx_food_cuisine_type_category_id` |
| `FoodRepository.searchFoods` 태그 조건 | `food_id`, `tag` | `uk_food_tags_food_id_tag` |
| `FoodRepository.findByCuisineTypeAndCategoryAndName` (Batch) | `cuisine_type`, `category`, `name` | `idx_food_cuisine_type_category_id`로 앞선 필터 지원 후 `name` 잔여 조건 평가 |
| `MukbangVideoRepository.findByFood_Id` 최신순 | `food_id`, `uploaded_at`, `id` | `idx_mukbang_video_food_uploaded` |
| `MukbangVideoRepository.findByFood_Id` 좋아요순 | `food_id`, `likes`, `id` | `idx_mukbang_video_food_likes` |
| `MukbangVideoRepository.findByFood_Id` 조회수순 | `food_id`, `views`, `id` | `idx_mukbang_video_food_views` |
| `MukbangVideoRepository.findByFoodAndVideoId` (Batch) | `food_id`, `video_id` | `uk_mukbang_video_food_video_id` |
| AI 레시피의 음식별 일대일 조회 | `food_id` | `food_ai_recipes.food_id`의 unique 컬럼 제약 |
| 옵션 Repository 정렬 조회 | `option_cd` | 각 옵션 테이블의 PK (`option_cd`) |

`FoodRepository.searchFoods`의 `name LIKE '%keyword%'`와
`FoodRepository.findAllByNormalizedNameIn`의 `lower(name)`은 일반 B-tree 인덱스로 직접
지원되지 않는다. 음식 데이터 증가로 검색 지연이 발생하면 전문 검색 인덱스 또는 정규화된
별도 검색 컬럼을 검토한다.

## 회원과 인증

| Repository 작업 | 주요 조건과 정렬 | 지원 인덱스·제약 |
| --- | --- | --- |
| `MemberProfileRepository.findBySsoProviderAndSsoExternalId` | `sso_provider`, `sso_external_id` | `uk_member_profile_sso_account` |
| 탈퇴 tombstone 보존 배치 대상 조회 | `status`, `withdrawn_at`, `id` 정렬과 조회 개수 제한 | `idx_member_profile_tombstone_retention` |
| `MemberRefreshTokenRepository.findByTokenHash` 및 잠금 조회 | `token_hash` | `uk_member_refresh_token_hash` |
| 토큰 재사용 탐지 후 패밀리 잠금·폐기 | `token_family_id` | `idx_member_refresh_token_family` |
| 회원의 전체 로그인 세션 조회·폐기 | `member_id` | `idx_member_refresh_token_member` |
| 만료·폐기 Refresh Token 보존 배치 대상 조회 | `expires_at`, `revoked_at`, `id` 정렬과 token family 보호 조건 | `idx_member_refresh_token_retention`, `idx_member_refresh_token_family` |

## 개인정보 동의

| Repository 작업 | 주요 조건과 정렬 | 지원 인덱스·제약 |
| --- | --- | --- |
| `ConsentDocumentRepository.findCurrentByType` | `consent_type = ?`, `effective_at <= ?`, `effective_at DESC`, `created_at DESC`, `id DESC`, 1건 제한 | `idx_consent_document_type_effective (consent_type, effective_at, id)`로 유형·시행 시각 범위와 정렬 일부 지원. 같은 시행 시각의 `created_at` 정렬은 잔여 정렬 |
| 현재 필수 문서 ID 검증과 문서 단건 조회 | `id` | `consent_documents` PK |
| 동의 문서 유형·버전 중복 방지 | `consent_type`, `document_version` | `uk_consent_document_type_version` |
| `MemberConsentRepository.findAllByMemberIdOrderByDecidedAtAscIdAsc` | `member_id`, `decided_at ASC`, `id ASC` | `idx_member_consent_member_decided` |
| `MemberConsentRepository.findRecentByMemberIdAndType` | `member_id`, 동의 문서의 `consent_type`, `decided_at DESC`, `id DESC`, 조회 개수 제한 | `idx_member_consent_member_decided`로 회원 필터와 최신순 정렬 지원. 문서 유형은 `consent_documents` PK 조인 후 평가 |
| `MemberConsentRepository.existsAgreedExistingMemberConfirmation` | `member_id`, 동의 문서의 `consent_type`, `existing_member_confirmation_version`, `decision` | `idx_member_consent_member_decided`로 회원 범위를 먼저 제한하고 `consent_documents` PK 조인 후 확인 정책 버전·결정을 평가 |
| 회원 탈퇴 시 `MemberConsentRepository.deleteAllByMemberId` | `member_id` | `idx_member_consent_member_decided`의 선두 컬럼 |
| 문서 버전별 동의 결정 감사 조회 대비 (현재 직접 Repository 메서드 없음) | `consent_document_id`, `decided_at`, `id` | `idx_member_consent_document_decided` |
| `MemberHistoryUsageConsentRepository.findById`와 저장 | `member_id` | `member_history_usage_consents` PK |
| 배치의 현재 이력 활용 동의 확인 | `member_id`, `state`, `policy_version` | `member_history_usage_consents` PK로 회원 단건 탐색 후 상태·정책 버전 평가 |

`member_consents`는 결정을 덮어쓰지 않는 append-only 이력이다. 회원별 현재 선택 동의는
`idx_member_consent_member_decided`를 역방향 순회해 최신 결정을 찾고, 현재 문서 ID와
일치하는지 애플리케이션에서 판정한다. 문서 유형별 이력이 커져 조인 필터 비용이 유의미해지면
문서 유형을 이력 테이블에 중복 저장하기보다 실제 실행 계획과 데이터 분포를 먼저 확인한다.

`ConsentDocumentRepository.findCurrentByType`의 정렬에는 `created_at`이 포함되지만 현재
인덱스에는 포함되지 않는다. 동일한 `consent_type`, `effective_at`을 가진 문서가 반복 생성돼
잔여 정렬 비용이 커질 때만 `(consent_type, effective_at, created_at, id)` 확장을 검토한다.

## 좋아요

| Repository 작업 | 주요 조건과 정렬 | 지원 인덱스·제약 |
| --- | --- | --- |
| `LikedFoodRepository.findByMemberIdOrderByCreatedAtDesc` | `member_id`, `created_at`, `id` | `idx_liked_food_member_created` |
| 좋아요 존재 확인·단건 삭제 | `member_id`, `food_id` | `uk_liked_food_member_food` |
| 회원 탈퇴 시 좋아요 전체 삭제 | `member_id` | `idx_liked_food_member_created` 또는 `uk_liked_food_member_food`의 선두 컬럼 |

## 먹방 수집 배치

| Repository 작업 | 주요 조건과 정렬 | 지원 인덱스·제약 |
| --- | --- | --- |
| 검색 결과 목록 조회 | `cuisine_type`, `food_name`, `query`, `result_order`, `id` | `idx_mukbang_search_result_retention` |
| 검색 결과 중복 확인 | `cuisine_type`, `food_name`, `query`, `video_id` | `uk_mukbang_search_result` |
| 조합별 상위 결과 보존 삭제 | `cuisine_type`, `food_name`, `query`, `result_order`, `id` | `idx_mukbang_search_result_retention` |
| `FoodCollectionCursorRepository.findByCuisineType` | `cuisine_type` | `food_collection_cursors.cuisine_type`의 unique 컬럼 제약 |

## 엔티티 매핑 검증 테스트

| 모듈 | 검증 테스트 | 범위 |
| --- | --- | --- |
| `common-module` | `DomainIndexMappingTest` | 음식 필터, 음식 태그, 먹방 영상 |
| `backend` | `BackendIndexMappingTest` | 회원, 리프레시 토큰, 개인정보 동의 문서·결정 이력, 좋아요 |
| `batch` | `BatchIndexMappingTest` | 먹방 검색 결과, 수집 커서 |
| `common-module` | `SearchHistoryIndexMappingTest` | 검색 이력·집계·추천 품질 |

테스트는 인덱스 이름과 컬럼 순서가 Repository 쿼리 계약에서 이탈하는 것을 방지한다.
실제 운영 DB에 인덱스가 존재하는지와 옵티마이저가 사용하는지는 별도의 스키마 점검 및
`EXPLAIN`으로 확인한다.

## 변경 규칙

Repository 조건이나 정렬을 변경할 때 다음 항목을 함께 수행한다.

1. 등호·범위 조건과 정렬을 기준으로 복합 인덱스 컬럼 순서를 검토한다.
2. 해당 모듈의 `*IndexMappingTest`를 갱신한다.
3. 이 문서 또는 검색 이력 전용 추적 문서를 갱신한다.
4. 운영 스키마 변경 DDL과 롤백 절차를 준비한다.
5. 운영과 유사한 데이터 분포에서 `EXPLAIN`과 실행 시간을 확인한다.
