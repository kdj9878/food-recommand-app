package com.recommendfood.backend.bugreport.internal;

import java.time.LocalDateTime;

import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * 버그 리포트 엔티티 클래스
 * 
 * @author dongjun Kang
 * @since: 2026-06-25
 */
@Entity
@Table(name = "bug_reports")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BugReport {

    /**
     * 버그 리포트 ID
     */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * 디바이스 정보
     */
    @Column(nullable = false, length = 100)
    private String device;

    /**
     * 발생 시간
     */
    @Column(name = "occurred_at", nullable = false, length = 100)
    private String occurredAt;

    /**
     * 문제 설명
     */
    @Column(nullable = false, columnDefinition = "TEXT")
    private String issue;

    /**
     * 재현 단계
     */
    @Column(name = "reproduction_steps", nullable = false, columnDefinition = "TEXT")
    private String reproductionSteps;

    /**
     * 수신 시간
     */
    @CreationTimestamp
    @ColumnDefault("CURRENT_TIMESTAMP")
    @Column(name = "received_at", nullable = false, updatable = false)
    private LocalDateTime receivedAt;
}
