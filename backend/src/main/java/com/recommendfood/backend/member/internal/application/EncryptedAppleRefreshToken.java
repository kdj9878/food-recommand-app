package com.recommendfood.backend.member.internal.application;

import java.util.Arrays;

/**
 * DB에 저장할 Apple refresh token AES-GCM 암호화 결과.
 *
 * @param ciphertext 128-bit authentication tag를 포함한 암호문
 * @param iv 암호화마다 새로 생성한 96-bit nonce
 * @param keyVersion 복호화 키 선택에 사용할 버전
 */
record EncryptedAppleRefreshToken(byte[] ciphertext, byte[] iv, String keyVersion) {

    EncryptedAppleRefreshToken {
        ciphertext = Arrays.copyOf(ciphertext, ciphertext.length);
        iv = Arrays.copyOf(iv, iv.length);
    }

    @Override
    public byte[] ciphertext() {
        return Arrays.copyOf(ciphertext, ciphertext.length);
    }

    @Override
    public byte[] iv() {
        return Arrays.copyOf(iv, iv.length);
    }
}
