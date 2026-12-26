package com.recommendfood.backend.updates.internal.application;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.domain.PageRequest;

import com.recommendfood.backend.updates.internal.domain.UpdateEntry;
import com.recommendfood.backend.updates.internal.repository.UpdateRepository;
import com.recommendfood.backend.updates.internal.repository.JapaneseUpdateRepository;

class UpdateServiceTest {
    private static final Instant NOW = Instant.parse("2026-11-12T00:00:00Z");
    private final UpdateRepository repository = mock(UpdateRepository.class);
    private final JapaneseUpdateRepository japaneseRepository = mock(JapaneseUpdateRepository.class);
    private final UpdateService service = new UpdateService(repository, Clock.fixed(NOW, ZoneOffset.UTC), japaneseRepository);

    @Test
    void returnsDetailsAndContinuesWithOriginalSnapshotAndTieBreaker() {
        var first = entry(3, NOW, "1.0.3");
        var second = entry(2, NOW, null);
        var third = entry(1, NOW.minusSeconds(1), null);
        var change = mock(UpdateEntry.Change.class);
        when(change.getCategory()).thenReturn("FOOD");
        when(change.getDescription()).thenReturn("음식 추가");
        when(first.getChanges()).thenReturn(List.of(change));
        when(repository.findPublished(NOW, PageRequest.of(0, 3))).thenReturn(List.of(first, second, third));
        var page = service.list(null, 2);
        assertThat(page.items()).extracting(UpdateService.UpdateItem::id).containsExactly(3L, 2L);
        assertThat(page.items().getFirst().changes()).containsExactly(new UpdateService.ChangeItem("FOOD", "음식 추가"));
        assertThat(page.items().getFirst().appVersion()).isEqualTo("1.0.3");
        assertThat(page.items().get(1).appVersion()).isNull();
        when(repository.findBefore(NOW, NOW, 2, PageRequest.of(0, 3))).thenReturn(List.of(third));
        var later = new UpdateService(repository, Clock.fixed(NOW.plusSeconds(60), ZoneOffset.UTC), japaneseRepository);
        var last = later.list(page.nextCursor(), 2);
        assertThat(last.items()).extracting(UpdateService.UpdateItem::id).containsExactly(1L);
        assertThat(last.nextCursor()).isNull();
    }

    @Test
    void emptyAndExactlyFullPagesHaveNoCursor() {
        when(repository.findPublished(NOW, PageRequest.of(0, 2))).thenReturn(List.of());
        assertThat(service.list(null, 1)).isEqualTo(new UpdateService.UpdatePage(List.of(), null));
        var only = entry(1, NOW, null);
        when(repository.findPublished(NOW, PageRequest.of(0, 2))).thenReturn(List.of(only));
        assertThat(service.list(null, 1).nextCursor()).isNull();
        when(repository.findPublished(NOW, PageRequest.of(0, 51))).thenReturn(List.of(only));
        assertThat(service.list(null, 50).nextCursor()).isNull();
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 0, 51})
    void rejectsOutOfRangeSizes(int size) {
        assertThatThrownBy(() -> service.list(null, size)).isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(repository);
    }

    @Test
    void rejectsMalformedAndImpossibleCursorsBeforeQuery() {
        var invalid = new ArrayList<>(List.of("", "!", "a".repeat(257)));
        for (String raw : List.of("missing", "invalid|invalid|1", NOW + "|" + NOW + "|x",
                NOW + "|" + NOW + "|0", NOW + "|" + NOW + "|-1",
                NOW.plusSeconds(1) + "|" + NOW + "|1", NOW + "|" + NOW.plusSeconds(1) + "|1",
                "0001-01-01T00:00:00Z|0001-01-01T00:00:00Z|1",
                NOW + "|0001-01-01T00:00:00Z|1")) {
            invalid.add(Base64.getUrlEncoder().encodeToString(raw.getBytes(StandardCharsets.UTF_8)));
        }
        for (var cursor : invalid) {
            assertThatThrownBy(() -> service.list(cursor, 20))
                    .isInstanceOf(IllegalArgumentException.class).hasMessage("Invalid update cursor.");
        }
        verifyNoInteractions(repository);
    }

    @Test
    void rejectsForeignLanguagePrefixInJapaneseCursorBeforeQuery() {
        var cursor = Base64.getUrlEncoder().encodeToString(("ko|" + NOW + "|" + NOW + "|1").getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> service.list(cursor, 20, com.recommendfood.common.localization.ContentLanguage.JAPANESE))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(japaneseRepository);
    }

    private UpdateEntry entry(long id, Instant publishedAt, String version) {
        var entry = mock(UpdateEntry.class);
        when(entry.getId()).thenReturn(id);
        when(entry.getTitle()).thenReturn("서비스 개선");
        when(entry.getAppVersion()).thenReturn(version);
        when(entry.getPublishedAt()).thenReturn(publishedAt);
        when(entry.getChanges()).thenReturn(List.of());
        return entry;
    }
}
