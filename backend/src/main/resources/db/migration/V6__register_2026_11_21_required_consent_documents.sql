-- 2026년 11월 21일 시행 Apple 로그인 반영 필수 문서 등록
-- effective_at은 2026-11-21 00:00:00 Asia/Seoul의 UTC Instant 저장값

INSERT INTO consent_documents (
    id,
    consent_type,
    document_version,
    title,
    required,
    existing_member_confirmation_version,
    effective_at,
    content_url,
    content_hash,
    created_at
) VALUES
(
    UNHEX(REPLACE('20000000-0000-4000-8000-000000000007', '-', '')),
    'SERVICE_TERMS',
    '2026-11-21',
    '서비스 이용약관',
    TRUE,
    '2026-11-21',
    '2026-11-20 15:00:00.000000',
    'https://meochuri.xyz/legal/terms/2026-11-21',
    '18230b3d40ea0270ea23f09ebb6f0dae762026ecee9b97cf442b30903e717922',
    CURRENT_TIMESTAMP(6)
),
(
    UNHEX(REPLACE('20000000-0000-4000-8000-000000000008', '-', '')),
    'PRIVACY_PROCESSING',
    '2026-11-21',
    '개인정보 처리방침',
    TRUE,
    NULL,
    '2026-11-20 15:00:00.000000',
    'https://meochuri.xyz/legal/privacy/2026-11-21',
    '362212c61b31982d1cae339d16b56bb89fccf244450fbce82ca4a2871c6c8eb8',
    CURRENT_TIMESTAMP(6)
);
