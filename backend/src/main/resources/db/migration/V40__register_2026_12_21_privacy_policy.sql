-- Google ID Token의 서버 일시 처리 설명을 정정한 확인 전용 문서 등록
-- 등록 시 이미 도달한 UTC 시행 기준으로 즉시 선택. 기존 원문·동의 이력 보존
INSERT INTO consent_documents (
    id, consent_type, document_version, title, required,
    existing_member_confirmation_version, effective_at, content_url, content_hash, created_at
) VALUES (
    UNHEX(REPLACE('20000000-0000-4000-8000-000000000011', '-', '')),
    'PRIVACY_PROCESSING',
    '2026-12-21',
    '개인정보 처리방침',
    TRUE,
    NULL,
    '2026-12-21 00:20:42.000000',
    'https://meochuri.xyz/legal/privacy/2026-12-21',
    'aeeab577318bb3e86cafb1b749f61ce10eae26d8957313a0d939e6c2132b5ed9',
    CURRENT_TIMESTAMP(6)
);
