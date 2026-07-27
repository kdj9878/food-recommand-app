package com.recommendfood.backend.searchhistory.internal.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;

import com.recommendfood.common.domain.searchhistory.FoodSelectionEvent;

@DataJpaTest
class FoodSelectionEventRepositoryTest {

    private static final UUID MEMBER_ID =
            UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID EVENT_ID =
            UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID SESSION_ID =
            UUID.fromString("33333333-3333-3333-3333-333333333333");
    private static final Instant OCCURRED_AT = Instant.parse("2026-07-27T12:00:00Z");

    @Autowired
    FoodSelectionEventRepository repository;

    @DisplayName("회원과 클라이언트 이벤트 ID로 선택 이벤트를 조회한다")
    @Test
    void findsByMemberAndEventId() {
        FoodSelectionEvent event = event(MEMBER_ID, EVENT_ID);
        repository.saveAndFlush(event);

        assertThat(event.isNew()).isFalse();
        assertThat(repository.findByMemberIdAndEventId(MEMBER_ID, EVENT_ID))
                .contains(event);
        assertThat(repository.findByMemberIdAndEventId(UUID.randomUUID(), EVENT_ID))
                .isEmpty();
    }

    @DisplayName("같은 회원의 클라이언트 이벤트 ID는 중복 저장할 수 없다")
    @Test
    void enforcesMemberEventIdUniqueness() {
        repository.saveAndFlush(event(MEMBER_ID, EVENT_ID));

        assertThatThrownBy(() -> repository.saveAndFlush(event(MEMBER_ID, EVENT_ID)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @DisplayName("회원이 다르면 같은 클라이언트 이벤트 ID를 사용할 수 있다")
    @Test
    void allowsSameEventIdForDifferentMembers() {
        repository.saveAndFlush(event(MEMBER_ID, EVENT_ID));
        repository.saveAndFlush(event(UUID.randomUUID(), EVENT_ID));

        assertThat(repository.count()).isEqualTo(2);
    }

    private FoodSelectionEvent event(UUID memberId, UUID eventId) {
        return FoodSelectionEvent.create(
                memberId,
                eventId,
                SESSION_ID,
                10L,
                0,
                OCCURRED_AT
        );
    }
}
