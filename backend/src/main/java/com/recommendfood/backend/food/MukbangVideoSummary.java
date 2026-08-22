package com.recommendfood.backend.food;

/**
 * 음식에 연결된 먹방 영상의 화면 표시용 요약입니다.
 *
 * <p>업로드 경과 시간과 집계 수치는 API 소비자가 그대로 표시할 수 있도록
 * 사람이 읽기 쉬운 문자열로 변환된 값입니다.</p>
 *
 * @param title 영상 제목
 * @param creator 영상 제작자 또는 채널 이름
 * @param uploadedAgo 현재 시각을 기준으로 변환한 업로드 경과 문구
 * @param likes 축약 표기된 좋아요 수
 * @param views 축약 표기된 조회수
 * @param thumbnailUrl 영상 썸네일 URL
 * @param videoUrl 영상을 재생할 외부 URL
 */
public record MukbangVideoSummary(
        String title,
        String creator,
        String uploadedAgo,
        String likes,
        String views,
        String thumbnailUrl,
        String videoUrl
) {
}
