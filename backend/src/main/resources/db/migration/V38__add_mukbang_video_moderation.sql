-- 기존 영상은 삭제·자동 승인하지 않고 미확인·미검수로 전환
ALTER TABLE mukbang_videos
    ADD COLUMN youtube_age_restriction VARCHAR(20) NOT NULL DEFAULT 'UNKNOWN',
    ADD COLUMN safety_checked_at DATETIME(6) NULL,
    ADD COLUMN review_status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    ADD COLUMN reviewed_at DATETIME(6) NULL,
    ADD COLUMN review_note VARCHAR(500) NULL,
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0,
    ADD CONSTRAINT chk_mukbang_age_restriction CHECK (
        BINARY youtube_age_restriction IN ('UNKNOWN', 'NOT_RESTRICTED', 'RESTRICTED')),
    ADD CONSTRAINT chk_mukbang_review_status CHECK (
        BINARY review_status IN ('PENDING', 'APPROVED', 'BLOCKED')),
    ADD CONSTRAINT chk_mukbang_approval CHECK (
        BINARY review_status <> 'APPROVED' OR (
            BINARY youtube_age_restriction = 'NOT_RESTRICTED'
            AND safety_checked_at IS NOT NULL AND reviewed_at IS NOT NULL
            AND review_note IS NOT NULL AND CHAR_LENGTH(TRIM(review_note)) BETWEEN 1 AND 500)),
    DROP INDEX idx_mukbang_video_food_uploaded,
    DROP INDEX idx_mukbang_video_food_likes,
    DROP INDEX idx_mukbang_video_food_views,
    ADD INDEX idx_mukbang_video_food_uploaded
        (food_id, review_status, youtube_age_restriction, uploaded_at, id),
    ADD INDEX idx_mukbang_video_food_likes
        (food_id, review_status, youtube_age_restriction, likes, id),
    ADD INDEX idx_mukbang_video_food_views
        (food_id, review_status, youtube_age_restriction, views, id);
