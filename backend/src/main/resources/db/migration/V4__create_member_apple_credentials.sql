-- Apple refresh token을 애플리케이션 수준 AEAD 암호문으로 회원별 1건 저장
-- encryption_iv는 96-bit GCM nonce, encrypted_refresh_token은 authentication tag를 포함한 암호문

CREATE TABLE `member_apple_credentials` (
  `member_id` binary(16) NOT NULL,
  `encrypted_refresh_token` varbinary(2048) NOT NULL,
  `encryption_iv` binary(12) NOT NULL,
  `key_version` varchar(50) NOT NULL,
  `created_at` datetime(6) NOT NULL,
  `updated_at` datetime(6) NOT NULL,
  PRIMARY KEY (`member_id`),
  CONSTRAINT `fk_member_apple_credential_member`
    FOREIGN KEY (`member_id`) REFERENCES `member_profiles` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
