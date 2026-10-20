package com.recommendfood.batch.records;

import java.time.Instant;
import java.util.Arrays;
import java.util.UUID;

/** Batch가 잠근 Apple token 철회 outbox 작업. */
public record AppleTokenRevocationTask(
        UUID id,
        UUID memberId,
        byte[] ciphertext,
        byte[] iv,
        String keyVersion,
        String status,
        int attemptCount,
        Instant nextAttemptAt
) {
    /** 배열 필드를 복사해 작업 자료를 보호한다. */
    public AppleTokenRevocationTask {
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
