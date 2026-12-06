-- V21 적용 후 DBA가 실행하는 권한 설정. 기존 사용자·비밀번호·권한은 자동 변경하지 않음.
-- 아래 역할만 부여한 개인별 새 계정 사용. 공유 서비스 계정·root 자격 증명 배포 금지.
CREATE ROLE IF NOT EXISTS 'meochuri_support_reader', 'meochuri_audit_exporter';
GRANT EXECUTE ON PROCEDURE `food-recommend-service`.privacy_support_read TO 'meochuri_support_reader';
GRANT EXECUTE ON PROCEDURE `food-recommend-service`.privacy_audit_export TO 'meochuri_audit_exporter';
GRANT EXECUTE ON PROCEDURE `food-recommend-service`.privacy_audit_prune TO 'meochuri_audit_exporter';
