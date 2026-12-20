package com.recommendfood.batch.repository;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.recommendfood.batch.client.YoutubeMukbangClient;
import com.recommendfood.batch.config.MukbangCollectionProperties;
import com.recommendfood.batch.service.MukbangMetadataRefreshService;
import com.recommendfood.common.domain.*;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers(disabledWithoutDocker = true)
class MukbangMetadataRefreshMySqlIntegrationTest {
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4");
    @Autowired MukbangVideoRepository videos;
    @Autowired TestEntityManager em;
    @DynamicPropertySource static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.datasource.driver-class-name", MYSQL::getDriverClassName);
    }

    @Test
    void cursorUsesStableIdBoundsAndRefreshPersistsUnknownWithoutDeletingUnavailableVideo() {
        var food = em.persist(Food.create("밥", "rice", "KR", "RICE", "짧음", "설명", List.of("MILD")));
        var first = video(food, "first");
        var second = video(food, "second");
        long upper = videos.maximumId();
        video(food, "later");
        em.flush();
        assertThat(videos.findByIdGreaterThanAndIdLessThanEqualOrderByIdAsc(first.getId(), upper, PageRequest.of(0, 50)))
                .extracting(MukbangVideo::getId).containsExactly(second.getId());
        var youtube = mock(YoutubeMukbangClient.class);
        when(youtube.fetchMetadata("test-key", List.of("first", "second"))).thenReturn(Map.of());
        var service = new MukbangMetadataRefreshService(videos, youtube,
                new MukbangCollectionProperties(false, false, "", "", "", "test-key", "{food} 먹방", 50, 1, 100));
        assertThat(service.refresh(0, upper).lastId()).isEqualTo(second.getId());
        em.flush();
        em.clear();
        assertThat(videos.count()).isEqualTo(3);
        assertThat(videos.findById(first.getId()).orElseThrow().getYoutubeAgeRestriction()).isEqualTo(YoutubeAgeRestriction.UNKNOWN);
        assertThat(videos.findById(second.getId()).orElseThrow().getReviewStatus()).isEqualTo(VideoReviewStatus.PENDING);
        assertThat(videos.findById(second.getId()).orElseThrow().getSafetyCheckedAt()).isNotNull();
    }

    MukbangVideo video(Food food, String id) {
        var row = MukbangVideo.create(food, id);
        row.updateMetadata("title", "creator", Instant.EPOCH, 1L, 1L, "thumb", "url", Instant.EPOCH);
        row.updateAgeRestriction(YoutubeAgeRestriction.NOT_RESTRICTED, Instant.EPOCH);
        row.review(VideoReviewStatus.APPROVED, "verified", Instant.EPOCH);
        return em.persist(row);
    }
}
