package com.recommendfood.backend.food.internal.records;

/**
 * 먹방 비디오 응답 데이터를 표현하는 레코드 클래스.
 * <p>
 * 이 클래스는 특정 먹방 비디오에 대한 정보를 포함하며,
 * 클라이언트에게 비디오 데이터 응답으로 사용된다.
 * </p>
 *
 * <ul>
 *   <li>title: 비디오 제목</li>
 *   <li>creator: 비디오 제작자 또는 채널 이름</li>
 *   <li>uploadedAgo: 해당 비디오가 업로드된 지 경과된 시간</li>
 *   <li>likes: 비디오의 좋아요 수</li>
 *   <li>views: 비디오의 조회 수</li>
 *   <li>thumbnailUrl: 비디오의 썸네일 이미지 URL</li>
 *   <li>videoUrl: 비디오의 조회를 위한 URL</li>
 * </ul>
 */
public record MukbangVideoResponse(
        String title,
        String creator,
        String uploadedAgo,
        String likes,
        String views,
        String thumbnailUrl,
        String videoUrl
) {
}
