package com.recommendfood.batch.service;

/**
 * 한 번의 먹방 수집 작업에서 처리한 항목과 사용한 YouTube API 할당량이다.
 *
 * @param selectedFoods 이번 실행에서 수집 대상으로 선택한 음식 수
 * @param upsertedVideos 새로 저장하거나 기존 정보를 갱신한 동영상 수
 * @param usedQuotaUnits 이번 실행에서 소비한 YouTube API 할당량 단위
 */
public record MukbangCollectionResult(
        int selectedFoods,
        int upsertedVideos,
        int usedQuotaUnits
) {
}
