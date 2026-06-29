package com.recommendfood.batch.service;

/**
 * MukbangCollectionResult 클래스는 먹방 관련 데이터를 처리한 결과를 나타내는 레코드 객체이다.
 * 처리된 데이터에 대한 통계 정보를 포함한다.
 *
 * <p>이 클래스는 아래의 정보를 기록한다:
 * <ul>
 *   <li>선택된 음식의 개수</li>
 *   <li>업서트된(삽입 또는 갱신된) 비디오의 개수</li>
 *   <li>사용된 할당량 단위</li>
 * </ul>
 */
public record MukbangCollectionResult(
        int selectedFoods,
        int upsertedVideos,
        int usedQuotaUnits
) {
}
