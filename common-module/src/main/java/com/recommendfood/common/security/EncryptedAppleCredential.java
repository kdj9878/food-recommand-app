package com.recommendfood.common.security;

import java.util.Arrays;

/**
 * Apple refresh token AES-GCM 암호화 결과.
 *
 * @param ciphertext 128-bit authentication tag를 포함한 암호문
 * @param iv 암호화마다 새로 생성한 96-bit nonce
 * @param keyVersion 복호화 키 선택에 사용할 버전
 */
public record EncryptedAppleCredential(byte[] ciphertext, byte[] iv, String keyVersion) {

    /** 전달받은 배열을 복사해 외부 변경으로부터 암호화 자료를 보호한다. */
    public EncryptedAppleCredential {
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
