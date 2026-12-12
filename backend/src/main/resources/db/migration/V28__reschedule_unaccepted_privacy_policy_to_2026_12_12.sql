-- 12월 15일 예정본의 시행 일정을 12월 12일 17:05 KST로 변경
-- 공개된 날짜별 원문·V23 파일·과거 회원 결정은 보존
-- 이미 시행되었거나 확인 이력이 생긴 예정본은 덮어쓰지 않고 중단
CREATE TEMPORARY TABLE privacy_schedule_guard (
    candidate_count INT NOT NULL,
    referenced_count INT NOT NULL,
    replacement_count INT NOT NULL,
    CONSTRAINT chk_privacy_schedule_guard CHECK (
        candidate_count = 1 AND referenced_count = 0 AND replacement_count = 0
    )
);

INSERT INTO privacy_schedule_guard
SELECT
    (SELECT COUNT(*) FROM consent_documents
     WHERE id = UNHEX(REPLACE('20000000-0000-4000-8000-000000000010', '-', ''))
       AND consent_type = 'PRIVACY_PROCESSING' AND document_version = '2026-12-15'
       AND required = TRUE AND existing_member_confirmation_version IS NULL
       AND effective_at = '2026-12-14 15:00:00.000000'
       -- 시행 후 신규 DB를 구성하며 V23을 처음 재생한 경우는 공개 이력 없음
       AND (effective_at > CURRENT_TIMESTAMP(6) OR created_at >= effective_at)
       AND content_url = 'https://meochuri.xyz/legal/privacy/2026-12-15'
       AND content_hash = 'b1e0ed4661ebd2c54bc15b06592e91c4b04025792e2529a3fc537738fdbe4f67'),
    (SELECT COUNT(*) FROM member_consents
     WHERE consent_document_id = UNHEX(REPLACE('20000000-0000-4000-8000-000000000010', '-', ''))),
    (SELECT COUNT(*) FROM consent_documents
     WHERE consent_type = 'PRIVACY_PROCESSING' AND document_version = '2026-12-12');

UPDATE consent_documents
SET document_version = '2026-12-12',
    effective_at = '2026-12-12 08:05:00.000000',
    content_url = 'https://meochuri.xyz/legal/privacy/2026-12-12',
    content_hash = '068f0580103196a84589fd3317e9a6c5006388a5e91c4fff7edd9d5948cd78f9'
WHERE id = UNHEX(REPLACE('20000000-0000-4000-8000-000000000010', '-', ''));

DROP TEMPORARY TABLE privacy_schedule_guard;
