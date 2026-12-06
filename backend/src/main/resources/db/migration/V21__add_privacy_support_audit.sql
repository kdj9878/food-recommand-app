-- 운영자에게 테이블 SELECT 대신 이 프로시저의 EXECUTE만 부여하는 개인정보 지원 경로.
-- 감사 기록에는 조회 결과·검색어·SSO 식별자·토큰 원문을 포함하지 않음.
CREATE TABLE privacy_access_audit (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    occurred_at DATETIME(6) NOT NULL,
    actor VARCHAR(288) NOT NULL,
    connection_id BIGINT UNSIGNED NOT NULL,
    member_id BINARY(16) NOT NULL,
    scope VARCHAR(20) NOT NULL,
    ticket VARCHAR(64) NOT NULL,
    INDEX idx_privacy_access_audit_retention (occurred_at, id)
) ENGINE=InnoDB;

DELIMITER $$
CREATE PROCEDURE privacy_support_read(IN p_member VARCHAR(36), IN p_scope VARCHAR(20), IN p_ticket VARCHAR(64))
SQL SECURITY DEFINER
BEGIN
    DECLARE locked INT DEFAULT 0;
    DECLARE audit_id BIGINT;
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        ROLLBACK;
        IF locked = 1 THEN
            DO RELEASE_LOCK('meochuri_privacy_audit_append');
        END IF;
        RESIGNAL;
    END;
    IF p_member IS NULL OR NOT REGEXP_LIKE(p_member, '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$', 'c')
       OR p_scope IS NULL OR BINARY p_scope NOT IN ('profile', 'consents', 'activity')
       OR p_ticket IS NULL OR NOT REGEXP_LIKE(p_ticket, '^[A-Z0-9][A-Z0-9-]{0,63}$', 'c') THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Invalid support request';
    END IF;
    -- 커밋 순서와 ID 순서 일치: 증분 외부 전송에서 미커밋 행 누락 방지
    SELECT GET_LOCK('meochuri_privacy_audit_append', 10) INTO locked;
    IF locked IS NULL OR locked <> 1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Audit writer unavailable';
    END IF;
    START TRANSACTION;
    INSERT INTO privacy_access_audit(occurred_at, actor, connection_id, member_id, scope, ticket)
        VALUES (UTC_TIMESTAMP(6), USER(), CONNECTION_ID(), UUID_TO_BIN(p_member), p_scope, p_ticket);
    SET audit_id = LAST_INSERT_ID();
    COMMIT;
    DO RELEASE_LOCK('meochuri_privacy_audit_append');
    SET locked = 0;
    -- 감사 저장을 확정한 뒤에만 조회 결과 공개. 호출자의 ROLLBACK으로 감사 삭제 불가
    SELECT JSON_OBJECT('auditId', audit_id, 'scope', p_scope, 'memberId', p_member) AS result;
    IF BINARY p_scope = 'profile' THEN
        SELECT JSON_OBJECT('memberId', BIN_TO_UUID(id), 'status', status,
            'birthYear', birth_year, 'gender', gender, 'createdAtUtc', created_at,
            'updatedAtUtc', updated_at, 'withdrawnAtUtc', withdrawn_at) AS result
        FROM member_profiles WHERE id = UUID_TO_BIN(p_member);
    ELSEIF BINARY p_scope = 'consents' THEN
        SELECT JSON_OBJECT('documentType', d.consent_type, 'version', d.document_version,
            'decision', c.decision, 'decidedAtUtc', c.decided_at) AS result
        FROM member_consents c JOIN consent_documents d ON d.id = c.consent_document_id
        WHERE c.member_id = UUID_TO_BIN(p_member)
        ORDER BY c.decided_at DESC, c.id DESC LIMIT 100;
    ELSE
        -- 장애 확인에 필요한 최근 이용 메타데이터만 공개, 검색어 원문 제외
        SELECT JSON_OBJECT('searchedAtUtc', searched_at, 'resultCount', result_count) AS result
        FROM food_search_sessions WHERE member_id = UUID_TO_BIN(p_member)
        ORDER BY searched_at DESC, id DESC LIMIT 100;
    END IF;
END$$

CREATE PROCEDURE privacy_audit_export(IN p_after BIGINT)
SQL SECURITY DEFINER
BEGIN
    IF p_after IS NULL OR p_after < 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Invalid audit cursor';
    END IF;
    SELECT JSON_OBJECT('id', id, 'occurredAtUtc', occurred_at, 'actor', actor,
        'connectionId', connection_id, 'memberId', BIN_TO_UUID(member_id),
        'scope', scope, 'ticket', ticket) AS result
    FROM privacy_access_audit WHERE id > p_after ORDER BY id LIMIT 500;
END$$

CREATE PROCEDURE privacy_audit_prune(IN p_exported BIGINT, IN p_days INT)
SQL SECURITY DEFINER
BEGIN
    IF p_exported IS NULL OR p_exported < 0 OR p_days IS NULL OR p_days NOT IN (400, 731) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Invalid audit retention';
    END IF;
    -- 외부 전송을 확인한 만료 기록만 소량 삭제. 회원 탈퇴 cascade와 무관한 법정 감사 기록
    DELETE FROM privacy_access_audit
    WHERE occurred_at < TIMESTAMPADD(DAY, -p_days, UTC_TIMESTAMP(6)) AND id <= p_exported
    ORDER BY occurred_at, id LIMIT 1000;
END$$
DELIMITER ;
