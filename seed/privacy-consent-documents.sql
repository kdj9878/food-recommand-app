-- 로컬 개발용 임시 개인정보 동의 문서 데이터.
-- 운영 환경 적용 금지. 실제 전문 게시와 해시 확정 후 별도 마이그레이션 필요.

SET @temporary_consent_effective_at = '2026-08-01 00:00:00';
SET @temporary_consent_created_at = UTC_TIMESTAMP();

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
)
SELECT
    UNHEX(REPLACE('10000000-0000-0000-0000-000000000001', '-', '')),
    'SERVICE_TERMS',
    'terms-dev-v1',
    '서비스 이용약관',
    TRUE,
    'terms-dev-v1',
    @temporary_consent_effective_at,
    'https://meochuri.xyz/terms/terms-dev-v1',
    '6ad474422c59562afef07b6aaf19b360ff469cdd24a8a3e484f813bb4e77ba4e',
    @temporary_consent_created_at
WHERE NOT EXISTS (
    SELECT 1
    FROM consent_documents
    WHERE consent_type = 'SERVICE_TERMS'
      AND document_version = 'terms-dev-v1'
);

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
)
SELECT
    UNHEX(REPLACE('10000000-0000-0000-0000-000000000002', '-', '')),
    'PRIVACY_PROCESSING',
    'privacy-processing-dev-v1',
    '개인정보 처리 안내',
    TRUE,
    'privacy-processing-dev-v1',
    @temporary_consent_effective_at,
    'https://meochuri.xyz/privacy/processing-dev-v1',
    '6cbfadc2d91d4532c42d78614b0e99f191c4cb80090c0249f6ba2a61606313ed',
    @temporary_consent_created_at
WHERE NOT EXISTS (
    SELECT 1
    FROM consent_documents
    WHERE consent_type = 'PRIVACY_PROCESSING'
      AND document_version = 'privacy-processing-dev-v1'
);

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
)
SELECT
    UNHEX(REPLACE('10000000-0000-0000-0000-000000000003', '-', '')),
    'HISTORY_USAGE',
    'privacy-v1',
    '검색·행동 이력 활용 동의',
    FALSE,
    NULL,
    @temporary_consent_effective_at,
    'https://meochuri.xyz/privacy/history-usage/privacy-v1',
    '15674cc82dd3997b0896750fd0eb62bb4059c701c74d76f121ebba4604048f8b',
    @temporary_consent_created_at
WHERE NOT EXISTS (
    SELECT 1
    FROM consent_documents
    WHERE consent_type = 'HISTORY_USAGE'
      AND document_version = 'privacy-v1'
);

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
)
SELECT
    UNHEX(REPLACE('10000000-0000-0000-0000-000000000004', '-', '')),
    'PERSONALIZED_ADS',
    'personalized-ads-dev-v1',
    '맞춤형 광고 활용 동의',
    FALSE,
    NULL,
    @temporary_consent_effective_at,
    'https://meochuri.xyz/privacy/personalized-ads-dev-v1',
    '8ed67738d5b7dd9282ac569ad7d3ae8d34dcacd50988b04a106b31c1b73db0ff',
    @temporary_consent_created_at
WHERE NOT EXISTS (
    SELECT 1
    FROM consent_documents
    WHERE consent_type = 'PERSONALIZED_ADS'
      AND document_version = 'personalized-ads-dev-v1'
);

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
)
SELECT
    UNHEX(REPLACE('10000000-0000-0000-0000-000000000005', '-', '')),
    'CRASH_DIAGNOSTICS',
    'crash-diagnostics-dev-v1',
    '오류·진단 데이터 처리 동의',
    FALSE,
    NULL,
    @temporary_consent_effective_at,
    'https://meochuri.xyz/privacy/crash-diagnostics-dev-v1',
    'c0a2f833ae6b70fd9c17886a9305e05d17ff5748da0d7aad7960883680921109',
    @temporary_consent_created_at
WHERE NOT EXISTS (
    SELECT 1
    FROM consent_documents
    WHERE consent_type = 'CRASH_DIAGNOSTICS'
      AND document_version = 'crash-diagnostics-dev-v1'
);
