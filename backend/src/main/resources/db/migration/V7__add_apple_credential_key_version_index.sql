-- 활성 키가 아닌 Apple credential의 제한 조회 지원

CREATE INDEX `idx_member_apple_credential_key_version`
ON `member_apple_credentials` (`key_version`, `member_id`);
