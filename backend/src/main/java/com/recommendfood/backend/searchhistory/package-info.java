/**
 * 회원의 음식 검색 이력과 검색 후 행동을 수집하고 관리하는 애플리케이션 모듈이다.
 *
 * <p>외부 모듈은 이 패키지에 공개된 API를 통해서만 검색 이력 기능을 사용하며,
 * 엔티티와 저장소를 포함한 구현 상세는 {@code internal} 패키지에 둔다.</p>
 */
@org.springframework.modulith.ApplicationModule
package com.recommendfood.backend.searchhistory;
