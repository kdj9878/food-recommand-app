package com.recommendfood.backend.member.internal.application;

import java.time.Clock;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.recommendfood.backend.member.internal.domain.AppleTokenRevocationJob;
import com.recommendfood.backend.member.internal.repository.AppleTokenRevocationJobRepository;

import lombok.RequiredArgsConstructor;

/** 탈퇴 회원의 Apple credential을 철회 outbox로 원자적으로 이동한다. */
@Service
@RequiredArgsConstructor
class AppleTokenRevocationService {
    private final AppleCredentialService credentialService;
    private final AppleTokenRevocationJobRepository jobRepository;
    private final Clock clock;

    /**
     * Apple credential이 있으면 원본 행을 제거하고 동일 암호문을 철회 작업으로 저장한다.
     *
     * @param memberId 탈퇴 회원 ID
     */
    @Transactional
    void scheduleForMember(UUID memberId) {
        credentialService.takeForRevocation(memberId)
                .ifPresent(material -> jobRepository.save(AppleTokenRevocationJob.create(
                        material.memberId(),
                        material.ciphertext(),
                        material.iv(),
                        material.keyVersion(),
                        clock.instant()
                )));
    }
}
