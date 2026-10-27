-- 미출시 문서의 시행일 보정: 한국 2026-10-27 00:00 = UTC 2026-10-26 15:00
-- 기존 V6/V8, 9월 원문과 회원 결정 이력은 보존. 영구 스키마 변경 없음
-- 예정본이 이미 동의되었거나 등록 상태가 달라졌으면 변경 전에 중단
CREATE TEMPORARY TABLE legal_revision_guard (
    candidate_count INT NOT NULL,
    referenced_count INT NOT NULL,
    replacement_count INT NOT NULL,
    CONSTRAINT chk_legal_revision_guard CHECK (
        candidate_count = 3 AND referenced_count = 0 AND replacement_count = 0
    )
);

INSERT INTO legal_revision_guard
SELECT
    (SELECT COUNT(*) FROM consent_documents
     WHERE document_version = '2026-11-21'
       AND consent_type IN ('SERVICE_TERMS', 'PRIVACY_PROCESSING', 'CRASH_DIAGNOSTICS')
       AND effective_at = '2026-11-20 15:00:00.000000'
       AND content_hash = CASE consent_type
           WHEN 'SERVICE_TERMS' THEN '18230b3d40ea0270ea23f09ebb6f0dae762026ecee9b97cf442b30903e717922'
           WHEN 'PRIVACY_PROCESSING' THEN '362212c61b31982d1cae339d16b56bb89fccf244450fbce82ca4a2871c6c8eb8'
           WHEN 'CRASH_DIAGNOSTICS' THEN '0ed269c1d924feda100435ef9af706baf33d8a77fac7aeaf99dc51edd505b1a0'
       END),
    (SELECT COUNT(*) FROM member_consents mc
     JOIN consent_documents d ON d.id = mc.consent_document_id
     WHERE d.document_version = '2026-11-21'
       AND d.consent_type IN ('SERVICE_TERMS', 'PRIVACY_PROCESSING', 'CRASH_DIAGNOSTICS')),
    (SELECT COUNT(*) FROM consent_documents
     WHERE document_version = '2026-10-27'
       AND consent_type IN ('SERVICE_TERMS', 'PRIVACY_PROCESSING', 'CRASH_DIAGNOSTICS'));

UPDATE consent_documents
SET document_version = '2026-10-27',
    effective_at = '2026-10-26 15:00:00.000000',
    existing_member_confirmation_version = CASE
        WHEN consent_type = 'SERVICE_TERMS' THEN '2026-10-27' ELSE NULL END,
    content_url = CASE consent_type
        WHEN 'SERVICE_TERMS' THEN 'https://meochuri.xyz/legal/terms/2026-10-27'
        WHEN 'PRIVACY_PROCESSING' THEN 'https://meochuri.xyz/legal/privacy/2026-10-27'
        WHEN 'CRASH_DIAGNOSTICS' THEN 'https://meochuri.xyz/legal/consents/crash-diagnostics/2026-10-27'
    END,
    content_hash = CASE consent_type
        WHEN 'SERVICE_TERMS' THEN 'ecac3c26f48cc503ca5810a51800205621f3f66da6fd78ff3725c91f1c627ec2'
        WHEN 'PRIVACY_PROCESSING' THEN '38106167f5fa46db2dda2a0105e66dd342dee7d19b84875fe5b98a754204477c'
        WHEN 'CRASH_DIAGNOSTICS' THEN 'a7dc6b064451bff587165fc3c29d1d7594e24a35b9d7f28dd1352c61776d7001'
    END
WHERE document_version = '2026-11-21'
  AND consent_type IN ('SERVICE_TERMS', 'PRIVACY_PROCESSING', 'CRASH_DIAGNOSTICS');

DROP TEMPORARY TABLE legal_revision_guard;
