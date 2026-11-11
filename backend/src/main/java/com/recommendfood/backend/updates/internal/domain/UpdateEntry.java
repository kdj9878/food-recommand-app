package com.recommendfood.backend.updates.internal.domain;

import java.time.Instant;
import java.util.List;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.BatchSize;

/** 앱 출시와 독립적으로 게시할 수 있는 서비스 업데이트 내역. */
@Entity
@Table(name = "service_updates", indexes = @Index(
        name = "idx_service_update_published", columnList = "published_at, id"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UpdateEntry {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(name = "app_version", length = 50)
    private String appVersion;

    @Column(name = "published_at", nullable = false)
    private Instant publishedAt;

    @ElementCollection
    @CollectionTable(name = "service_update_changes", joinColumns = @JoinColumn(name = "update_id"))
    @OrderColumn(name = "change_order")
    @BatchSize(size = 50)
    private List<Change> changes;

    /** 표시 순서를 보존하는 앱·서버·음식 변경 설명. */
    @Embeddable
    @Getter
    @NoArgsConstructor(access = AccessLevel.PROTECTED)
    public static class Change {
        @Column(nullable = false, length = 20)
        private String category;

        @Column(nullable = false, length = 2000)
        private String description;
    }
}
