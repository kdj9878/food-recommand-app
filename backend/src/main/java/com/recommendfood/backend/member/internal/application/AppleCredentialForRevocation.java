package com.recommendfood.backend.member.internal.application;

import java.util.Arrays;
import java.util.UUID;

/** 탈퇴 트랜잭션에서 credential 행을 철회 outbox로 옮길 때 사용하는 암호화 자료. */
record AppleCredentialForRevocation(
        UUID memberId,
        byte[] ciphertext,
        byte[] iv,
        String keyVersion
) {
    AppleCredentialForRevocation {
        ciphertext = Arrays.copyOf(ciphertext, ciphertext.length);
        iv = Arrays.copyOf(iv, iv.length);
    }

    @Override
    public byte[] ciphertext() { return Arrays.copyOf(ciphertext, ciphertext.length); }

    @Override
    public byte[] iv() { return Arrays.copyOf(iv, iv.length); }
}
