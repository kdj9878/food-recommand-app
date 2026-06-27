package com.recommendfood.backend.member.internal;

import java.util.Date;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * 회원 엔티티
 * 
 * @author dongjun Kang
 * @since: 2026-06-26
 */
@Entity
@Table(name = "member_profiles")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MemberProfile {

    /**
     * 회원 ID
     */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * 회원 이름
     */
    @Column(nullable = false, length = 100)
    private String name;

    /**
     * 성별
     */
    @Column(length = 20)
    private String gender;

    /**
     * 생년월일
     */
    @Column(name = "birth_year")
    private Date birthYear;
}
