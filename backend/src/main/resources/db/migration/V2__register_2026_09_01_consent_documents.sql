-- 2026년 9월 1일 시행 법적 문서의 불변 버전 등록
-- effective_at은 운영 JDBC Asia/Seoul 기준으로 2026-08-31T15:00:00Z를 표현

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
    UNHEX(REPLACE('20000000-0000-4000-8000-000000000001', '-', '')),
    'SERVICE_TERMS',
    '2026-09-01',
    '서비스 이용약관',
    TRUE,
    '2026-09-01',
    '2026-09-01 00:00:00.000000',
    'https://meochuri.xyz/legal/terms/2026-09-01',
    '7dc6d1cca1a4f5336cfc4c561120300a11ec54ce851dbf428a9720ac73468dde',
    CURRENT_TIMESTAMP(6)
),
(
    UNHEX(REPLACE('20000000-0000-4000-8000-000000000002', '-', '')),
    'PRIVACY_PROCESSING',
    '2026-09-01',
    '개인정보 처리방침',
    TRUE,
    NULL,
    '2026-09-01 00:00:00.000000',
    'https://meochuri.xyz/legal/privacy/2026-09-01',
    '43583d69da04d6c7020a043ab3da66ad9e7ccaf1d4e652a5e6445e9d968b8243',
    CURRENT_TIMESTAMP(6)
),
(
    UNHEX(REPLACE('20000000-0000-4000-8000-000000000003', '-', '')),
    'HISTORY_USAGE',
    '2026-09-01',
    '검색·행동 이력 활용 동의',
    FALSE,
    NULL,
    '2026-09-01 00:00:00.000000',
    'https://meochuri.xyz/legal/consents/history-usage/2026-09-01',
    '54132b36cbbdc9a375127cde61457ab05302971ad4c2d5ed310a31c41b5dfe0d',
    CURRENT_TIMESTAMP(6)
),
(
    UNHEX(REPLACE('20000000-0000-4000-8000-000000000004', '-', '')),
    'GOOGLE_PROFILE',
    '2026-09-01',
    'Google 프로필 정보 활용 동의',
    FALSE,
    NULL,
    '2026-09-01 00:00:00.000000',
    'https://meochuri.xyz/legal/consents/google-profile/2026-09-01',
    '8d2c285cf02f60b25e5c30d828bb6b3cd231b1372f6a3fbd8c0a2b2bbe45e0fa',
    CURRENT_TIMESTAMP(6)
),
(
    UNHEX(REPLACE('20000000-0000-4000-8000-000000000005', '-', '')),
    'PERSONALIZED_ADS',
    '2026-09-01',
    '맞춤형 광고 활용 동의',
    FALSE,
    NULL,
    '2026-09-01 00:00:00.000000',
    'https://meochuri.xyz/legal/consents/personalized-ads/2026-09-01',
    'abc9f0c875ed7366399ccdf834fee248fd5eb9a2e58a99a6aab84f4674c01ad8',
    CURRENT_TIMESTAMP(6)
),
(
    UNHEX(REPLACE('20000000-0000-4000-8000-000000000006', '-', '')),
    'CRASH_DIAGNOSTICS',
    '2026-09-01',
    '오류·진단 데이터 처리 동의',
    FALSE,
    NULL,
    '2026-09-01 00:00:00.000000',
    'https://meochuri.xyz/legal/consents/crash-diagnostics/2026-09-01',
    '9f6f3dd2f0eb479c0dd9a1f6c6ad0ab8ea977528e7fd0fa5b66a71cf9e56d7c0',
    CURRENT_TIMESTAMP(6)
);
