-- 검수한 국내 서비스 일본어 번역 6종 등록. HTTPS 전문 게시·검증 후 배포
-- 기준 정책·원문 해시 불일치는 NOT NULL 제약으로 전체 INSERT 실패
-- 기존 정책 ID·버전·확인 버전·회원 동의는 변경하지 않음
INSERT INTO consent_document_translations (
    id, consent_document_id, locale, title, content_url, content_hash, published_at
) VALUES
(
    UNHEX(REPLACE('21000000-0000-4000-8000-000000000001', '-', '')),
    (SELECT id FROM consent_documents
     WHERE consent_type = 'SERVICE_TERMS' AND document_version = '2026-10-27'
       AND content_hash = 'ecac3c26f48cc503ca5810a51800205621f3f66da6fd78ff3725c91f1c627ec2'),
    'ja', 'メチュリ利用規約',
    'https://meochuri.xyz/legal/ja/terms/2026-10-27',
    '0601fcf9c4a1a6afc5e4028a4fa306052ee63c5d6a8969616ab278dee06e4663',
    UTC_TIMESTAMP(6)
),
(
    UNHEX(REPLACE('21000000-0000-4000-8000-000000000002', '-', '')),
    (SELECT id FROM consent_documents
     WHERE consent_type = 'PRIVACY_PROCESSING' AND document_version = '2026-12-21'
       AND content_hash = 'aeeab577318bb3e86cafb1b749f61ce10eae26d8957313a0d939e6c2132b5ed9'),
    'ja', 'プライバシーポリシー',
    'https://meochuri.xyz/legal/ja/privacy/2026-12-21',
    'd8639198ee10c6cd09ae7d8ab5993ca0b75a5e107efdc47b75d8e5dfcad03eb1',
    UTC_TIMESTAMP(6)
),
(
    UNHEX(REPLACE('21000000-0000-4000-8000-000000000003', '-', '')),
    (SELECT id FROM consent_documents
     WHERE consent_type = 'HISTORY_USAGE' AND document_version = '2026-09-01'
       AND content_hash = '54132b36cbbdc9a375127cde61457ab05302971ad4c2d5ed310a31c41b5dfe0d'),
    'ja', '検索・行動履歴の利用に関する同意',
    'https://meochuri.xyz/legal/ja/consents/history-usage/2026-09-01',
    '477b1b35a799143f4eb8bb21e1ec3698b32c1c09ad9a27b01ca1e708e759f062',
    UTC_TIMESTAMP(6)
),
(
    UNHEX(REPLACE('21000000-0000-4000-8000-000000000004', '-', '')),
    (SELECT id FROM consent_documents
     WHERE consent_type = 'GOOGLE_PROFILE' AND document_version = '2026-09-01'
       AND content_hash = '8d2c285cf02f60b25e5c30d828bb6b3cd231b1372f6a3fbd8c0a2b2bbe45e0fa'),
    'ja', 'Googleプロフィール情報の利用に関する同意',
    'https://meochuri.xyz/legal/ja/consents/google-profile/2026-09-01',
    'f086b0f8f40562bc6fc74ba47d48491b919fab6c5453979bb5441d0eac81d4ad',
    UTC_TIMESTAMP(6)
),
(
    UNHEX(REPLACE('21000000-0000-4000-8000-000000000005', '-', '')),
    (SELECT id FROM consent_documents
     WHERE consent_type = 'PERSONALIZED_ADS' AND document_version = '2026-09-01'
       AND content_hash = 'abc9f0c875ed7366399ccdf834fee248fd5eb9a2e58a99a6aab84f4674c01ad8'),
    'ja', 'パーソナライズ広告の利用に関する同意',
    'https://meochuri.xyz/legal/ja/consents/personalized-ads/2026-09-01',
    'f082e0346e3579c7de0fb43c9aa9a3005c91f596daeab6145001fa5a8e012f6a',
    UTC_TIMESTAMP(6)
),
(
    UNHEX(REPLACE('21000000-0000-4000-8000-000000000006', '-', '')),
    (SELECT id FROM consent_documents
     WHERE consent_type = 'CRASH_DIAGNOSTICS' AND document_version = '2026-10-27'
       AND content_hash = 'a7dc6b064451bff587165fc3c29d1d7594e24a35b9d7f28dd1352c61776d7001'),
    'ja', 'エラー・診断データの処理に関する同意',
    'https://meochuri.xyz/legal/ja/consents/crash-diagnostics/2026-10-27',
    '1152692c29fff8e7142f912661e3c7188df6bbc0f0bc4a60aef7c827a00fd5f6',
    UTC_TIMESTAMP(6)
);
