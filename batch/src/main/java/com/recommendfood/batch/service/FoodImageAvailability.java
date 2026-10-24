package com.recommendfood.batch.service;

/** 신규 음식 등록에 필요한 승인 이미지의 존재 여부를 확인하는 저장소 경계. */
public interface FoodImageAvailability {

    /**
     * 영문명 기반 PNG 이미지가 설정된 저장소에 존재하는지 확인한다.
     *
     * @param englishName 공통 이미지 슬러그 규칙을 적용할 음식 영문명
     * @return 이미지가 있으면 {@code true}, 없으면 {@code false}
     * @throws IllegalStateException 권한 또는 통신 오류로 존재 여부를 확인하지 못한 경우
     */
    boolean exists(String englishName);
}
