package com.recommendfood.backend.food.internal.repository;

import static org.assertj.core.api.Assertions.*;
import com.recommendfood.common.domain.*;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@DataJpaTest(properties = {"spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create"})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers(disabledWithoutDocker = true)
class MukbangVideoRepositoryMySqlIntegrationTest {
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4");
    @Autowired TestEntityManager em;
    @Autowired MukbangVideoRepository videos;
    static final Instant NOW = Instant.parse("2026-12-19T00:00:00Z");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.datasource.driver-class-name", MYSQL::getDriverClassName);
    }

    @ParameterizedTest
    @ValueSource(strings = {"uploadedAt", "likes", "views"})
    void filtersBeforePagingForEverySort(String sort) {
        var food = em.persist(Food.create("밥", "rice", "KR", "RICE", "짧음", "설명", List.of("MILD")));
        video(food, "pending", 100, VideoReviewStatus.PENDING, YoutubeAgeRestriction.NOT_RESTRICTED);
        video(food, "blocked", 90, VideoReviewStatus.BLOCKED, YoutubeAgeRestriction.NOT_RESTRICTED);
        video(food, "restricted", 80, VideoReviewStatus.PENDING, YoutubeAgeRestriction.RESTRICTED);
        video(food, "unknown", 70, VideoReviewStatus.PENDING, YoutubeAgeRestriction.UNKNOWN);
        var first = video(food, "approved-first", 60, VideoReviewStatus.APPROVED, YoutubeAgeRestriction.NOT_RESTRICTED);
        var second = video(food, "approved-second", 50, VideoReviewStatus.APPROVED, YoutubeAgeRestriction.NOT_RESTRICTED);
        em.flush();
        em.clear();
        var ordering = Sort.by(Sort.Direction.DESC, sort, "id");
        assertThat(videos.findPublishableByFoodId(food.getId(), NOW.minusSeconds(30 * 86400L), PageRequest.of(0, 1, ordering)))
                .extracting(MukbangVideo::getId).containsExactly(first.getId());
        assertThat(videos.findPublishableByFoodId(food.getId(), NOW.minusSeconds(30 * 86400L), PageRequest.of(1, 1, ordering)))
                .extracting(MukbangVideo::getId).containsExactly(second.getId());
        assertThat(videos.findPublishableByFoodId(food.getId(), NOW.minusSeconds(30 * 86400L), PageRequest.of(2, 1, ordering))).isEmpty();
    }

    @Test
    void requiresFreshStrictAndAgeEvidenceAndAlwaysHonorsManualBlocks() {
        var food = em.persist(Food.create("밥", "rice", "KR", "RICE", "짧음", "설명", List.of("MILD")));
        var cutoff = NOW.minusSeconds(30 * 86400L);
        var automatic = video(food, "automatic", 60, VideoReviewStatus.PENDING, YoutubeAgeRestriction.NOT_RESTRICTED);
        automatic.recordStrictSearchMatch("밥 먹방", cutoff);
        var staleSearch = video(food, "stale-search", 100, VideoReviewStatus.PENDING, YoutubeAgeRestriction.NOT_RESTRICTED);
        staleSearch.recordStrictSearchMatch("밥 먹방", cutoff.minusNanos(1000));
        var staleAge = video(food, "stale-age", 90, VideoReviewStatus.PENDING, YoutubeAgeRestriction.NOT_RESTRICTED);
        staleAge.recordStrictSearchMatch("밥 먹방", NOW);
        staleAge.updateAgeRestriction(YoutubeAgeRestriction.NOT_RESTRICTED, cutoff.minusNanos(1000));
        var blocked = video(food, "blocked-auto", 80, VideoReviewStatus.BLOCKED, YoutubeAgeRestriction.NOT_RESTRICTED);
        blocked.recordStrictSearchMatch("밥 먹방", NOW);
        video(food, "not-discovered", 70, VideoReviewStatus.PENDING, YoutubeAgeRestriction.NOT_RESTRICTED);
        var manual = video(food, "manual", 50, VideoReviewStatus.APPROVED, YoutubeAgeRestriction.NOT_RESTRICTED);
        em.flush();
        em.clear();
        assertThat(videos.findPublishableByFoodId(food.getId(), cutoff, PageRequest.of(0, 50, Sort.by(Sort.Direction.DESC, "views", "id"))))
                .extracting(MukbangVideo::getId).containsExactly(automatic.getId(), manual.getId());
    }

    @Test
    void staleConcurrentReviewerCannotOverwriteRefresh() {
        var food = em.persist(Food.create("밥", "rice", "KR", "RICE", "짧음", "설명", List.of("MILD")));
        var video = video(food, "id", 1, VideoReviewStatus.PENDING, YoutubeAgeRestriction.NOT_RESTRICTED);
        em.flush();
        em.getEntityManager().createNativeQuery("update mukbang_videos set version=version+1 where id=:id")
                .setParameter("id", video.getId()).executeUpdate();
        video.review(VideoReviewStatus.APPROVED, "reviewed", NOW);
        assertThatThrownBy(() -> em.flush()).isInstanceOf(jakarta.persistence.OptimisticLockException.class);
    }

    MukbangVideo video(Food food, String id, long score, VideoReviewStatus review, YoutubeAgeRestriction restriction) {
        var video = MukbangVideo.create(food, id);
        video.updateMetadata(id, "creator", NOW.plusSeconds(score), score, score, "thumb", "url", NOW);
        video.updateAgeRestriction(restriction, NOW);
        video.review(review, "reviewed", NOW);
        return em.persist(video);
    }
}
