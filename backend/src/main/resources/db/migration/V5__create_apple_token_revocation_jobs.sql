-- 회원 탈퇴 후 Apple refresh token 철회를 비동기로 재시도하는 outbox

CREATE TABLE `apple_token_revocation_jobs` (
  `id` binary(16) NOT NULL,
  `member_id` binary(16) NOT NULL,
  `encrypted_refresh_token` varbinary(2048) NOT NULL,
  `encryption_iv` binary(12) NOT NULL,
  `key_version` varchar(50) NOT NULL,
  `status` varchar(20) NOT NULL,
  `attempt_count` int NOT NULL,
  `next_attempt_at` datetime(6) NULL,
  `last_attempt_at` datetime(6) NULL,
  `created_at` datetime(6) NOT NULL,
  `updated_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_apple_token_revocation_member` (`member_id`),
  KEY `idx_apple_token_revocation_due` (`status`, `next_attempt_at`, `id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
