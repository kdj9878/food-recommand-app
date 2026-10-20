package com.recommendfood.backend.member.internal.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.recommendfood.backend.member.internal.domain.MemberAppleCredential;

/** 회원별 Apple credential 영속성 저장소. */
public interface MemberAppleCredentialRepository
        extends JpaRepository<MemberAppleCredential, UUID> {
}
