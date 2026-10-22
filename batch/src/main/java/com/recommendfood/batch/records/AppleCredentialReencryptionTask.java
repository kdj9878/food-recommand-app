package com.recommendfood.batch.records;

import java.util.Objects;
import java.util.UUID;

import com.recommendfood.common.security.EncryptedAppleCredential;

/**
 * 잠금 상태에서 읽은 회원별 Apple credential 재암호화 입력.
 *
 * @param memberId credential 소유 회원
 * @param credential 현재 암호문과 복호화 메타데이터
 */
public record AppleCredentialReencryptionTask(
        UUID memberId,
        EncryptedAppleCredential credential
) {
    /** 필수 입력이 누락된 재암호화 작업 생성을 거부한다. */
    public AppleCredentialReencryptionTask {
        Objects.requireNonNull(memberId, "memberId");
        Objects.requireNonNull(credential, "credential");
    }
}
