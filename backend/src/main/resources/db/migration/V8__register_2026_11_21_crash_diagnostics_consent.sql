-- 수동 전송과 GDT 인계 이후 취소 한계를 고지하는 새 선택 동의 버전 등록
-- 한국 시간 2026-11-21 00:00:00을 UTC Instant로 저장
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
) VALUES (
    UNHEX(REPLACE('20000000-0000-4000-8000-000000000009', '-', '')),
    'CRASH_DIAGNOSTICS',
    '2026-11-21',
    '오류·진단 데이터 처리 동의',
    FALSE,
    NULL,
    '2026-11-20 15:00:00.000000',
    'https://meochuri.xyz/legal/consents/crash-diagnostics/2026-11-21',
    '0ed269c1d924feda100435ef9af706baf33d8a77fac7aeaf99dc51edd505b1a0',
    CURRENT_TIMESTAMP(6)
);
