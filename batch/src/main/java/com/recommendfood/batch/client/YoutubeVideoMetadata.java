package com.recommendfood.batch.client;

import java.time.Instant;
import com.recommendfood.common.domain.YoutubeAgeRestriction;

/**
 * YouTube 동영상의 메타데이터를 나타내는 클래스.
 * <p>
 * 이 클래스는 YouTube 동영상의 다양한 속성을 기록합니다.
 * 주로 유튜브 API 응답에서 추출한 데이터로 구성되며, YouTube 동영상의 식별자(ID), 제목, 작성자, 업로드 날짜,
 * 좋아요 수, 조회수, 썸네일 URL, 유튜브 URL을 포함합니다.
 * </p>
 *
 * <p>
 * 이 클래스는 데이터의 불변성을 보장하며, 레코드 타입으로 생성되었습니다.
 * YouTube API를 통해 데이터를 직접 가져오는 사용 사례 등에 적합합니다.
 * </p>
 *
 * @param videoId 동영상의 고유 식별자.
 * @param title 동영상 제목.
 * @param creator 동영상을 업로드한 채널(크리에이터)의 이름.
 * @param uploadedAt 동영상의 업로드 날짜 및 시간.
 * @param likes 동영상에 대한 좋아요 수.
 * @param views 동영상의 조회수.
 * @param thumbnailUrl 동영상의 썸네일 이미지 URL.
 * @param youtubeUrl 동영상의 유튜브 웹 페이지 URL.
 * @param ageRestriction YouTube 연령 제한 표시. 제한 표시 없음은 안전 승인이 아님
 */
public record YoutubeVideoMetadata(
        String videoId,
        String title,
        String creator,
        Instant uploadedAt,
        Long likes,
        Long views,
        String thumbnailUrl,
        String youtubeUrl,
        YoutubeAgeRestriction ageRestriction
) {
}
