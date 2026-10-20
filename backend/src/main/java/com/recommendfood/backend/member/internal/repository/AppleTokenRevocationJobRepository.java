package com.recommendfood.backend.member.internal.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.recommendfood.backend.member.internal.domain.AppleTokenRevocationJob;

/** Apple refresh token 철회 outbox 저장소. */
public interface AppleTokenRevocationJobRepository
        extends JpaRepository<AppleTokenRevocationJob, UUID> {}
