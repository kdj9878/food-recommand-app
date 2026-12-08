-- 접속·접근 감사와 AWS 위탁을 반영한 처리방침 확인 문서 등록
-- 한국 시간 2026-12-15 00:00의 UTC Instant. 기존 원문·결정 이력 보존
INSERT INTO consent_documents (
    id, consent_type, document_version, title, required,
    existing_member_confirmation_version, effective_at, content_url, content_hash, created_at
) VALUES (
    UNHEX(REPLACE('20000000-0000-4000-8000-000000000010', '-', '')),
    'PRIVACY_PROCESSING',
    '2026-12-15',
    '개인정보 처리방침',
    TRUE,
    NULL,
    '2026-12-14 15:00:00.000000',
    'https://meochuri.xyz/legal/privacy/2026-12-15',
    'b1e0ed4661ebd2c54bc15b06592e91c4b04025792e2529a3fc537738fdbe4f67',
    CURRENT_TIMESTAMP(6)
);
