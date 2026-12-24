package com.recommendfood.backend.updates.internal.application;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.List;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.recommendfood.backend.updates.internal.repository.UpdateRepository;
import com.recommendfood.backend.updates.internal.repository.JapaneseUpdateRepository;
import com.recommendfood.common.localization.ContentLanguage;

/** 공개된 업데이트 내역을 커서로 조회하고 전용 응답으로 변환하는 서비스. */
@Service
@Transactional(readOnly = true)
public class UpdateService {
    private static final Instant EARLIEST_PUBLICATION = Instant.parse("1000-01-01T00:00:00Z");
    private final UpdateRepository repository;
    private final Clock clock;
    private final JapaneseUpdateRepository japaneseRepository;

    public UpdateService(UpdateRepository repository, Clock clock, JapaneseUpdateRepository japaneseRepository) {
        this.repository = repository;
        this.clock = clock;
        this.japaneseRepository = japaneseRepository;
    }

    /**
     * 공개된 내역과 다음 페이지 커서를 반환한다.
     * @param cursor 첫 조회는 null, 이후에는 직전 응답의 nextCursor
     * @param size 페이지 크기, 1~50
     * @return 상세 변경 목록을 포함한 최신순 페이지
     * @throws IllegalArgumentException 크기 또는 커서가 유효하지 않은 경우
     */
    public UpdatePage list(String cursor, int size) {
        return list(cursor, size, ContentLanguage.KOREAN);
    }

    /**
     * 선택 언어로 공개된 업데이트 내역을 반환한다.
     *
     * <p>일본어는 번역된 게시물만으로 페이지를 계산하며 한국어로 대체하지 않는다.</p>
     * @param cursor 같은 언어의 직전 페이지 커서. 첫 요청은 null
     * @param size 페이지 크기, 1~50
     * @param language 서버가 협상한 표시 언어
     * @return 선택 언어의 게시물과 다음 커서
     * @throws IllegalArgumentException 크기 또는 커서 형식·언어가 잘못된 경우
     */
    public UpdatePage list(String cursor, int size, ContentLanguage language) {
        if (size < 1 || size > 50) throw new IllegalArgumentException("size must be between 1 and 50.");
        var now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        var position = cursor == null ? null : decode(cursor, now, language);
        var asOf = position == null ? now : position.asOf();
        // 일본어는 번역된 게시물만으로 페이지를 계산하며 한국어로 대체하지 않는다.
        if (language == ContentLanguage.JAPANESE) {
            var entries = japaneseRepository.findPublished(asOf,
                    position == null ? null : position.before(), position == null ? 0 : position.id(), size + 1);
            var visible = entries.stream().limit(size).toList();
            String next = null;
            if (entries.size() > size) {
                var last = visible.getLast();
                next = "ja|" + asOf + "|" + last.publishedAt() + "|" + last.id();
                next = Base64.getUrlEncoder().withoutPadding().encodeToString(next.getBytes(StandardCharsets.UTF_8));
            }
            return new UpdatePage(visible.stream().map(entry -> new UpdateItem(
                    entry.id(), entry.title(), entry.appVersion(), entry.publishedAt(), entry.changes().stream()
                            .map(change -> new ChangeItem(change.category(), change.description())).toList())).toList(), next);
        }
        var limit = PageRequest.of(0, size + 1);
        var entries = position == null ? repository.findPublished(asOf, limit)
                : repository.findBefore(asOf, position.before(), position.id(), limit);
        var visible = entries.stream().limit(size).toList();
        String next = null;
        if (entries.size() > size) {
            var last = visible.getLast();
            next = encode(asOf, last.getPublishedAt(), last.getId());
        }
        return new UpdatePage(visible.stream().map(entry -> new UpdateItem(
                entry.getId(), entry.getTitle(), entry.getAppVersion(), entry.getPublishedAt(),
                entry.getChanges().stream().map(change -> new ChangeItem(
                        change.getCategory(), change.getDescription())).toList())).toList(), next);
    }

    private Position decode(String cursor, Instant now, ContentLanguage language) {
        try {
            if (cursor.length() > 256) throw new IllegalArgumentException();
            var parts = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8).split("\\|", -1);
            int offset = language == ContentLanguage.JAPANESE ? 1 : 0;
            if (parts.length != 3 + offset || (offset == 1 && !"ja".equals(parts[0]))) throw new IllegalArgumentException();
            var position = new Position(Instant.parse(parts[offset]), Instant.parse(parts[offset + 1]), Long.parseLong(parts[offset + 2]));
            // MySQL DATETIME 범위를 벗어난 커서로 인한 바인딩 오류 방지
            if (position.id() <= 0 || position.asOf().isAfter(now) || position.before().isAfter(position.asOf())
                    || position.asOf().isBefore(EARLIEST_PUBLICATION)
                    || position.before().isBefore(EARLIEST_PUBLICATION)) {
                throw new IllegalArgumentException();
            }
            return position;
        } catch (RuntimeException exception) {
            throw new IllegalArgumentException("Invalid update cursor.");
        }
    }

    private String encode(Instant asOf, Instant before, long id) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(
                (asOf + "|" + before + "|" + id).getBytes(StandardCharsets.UTF_8));
    }

    private record Position(Instant asOf, Instant before, long id) { }
    public record UpdatePage(List<UpdateItem> items, String nextCursor) { }
    public record UpdateItem(long id, String title, String appVersion, Instant publishedAt,
                             List<ChangeItem> changes) { }
    public record ChangeItem(String category, String description) { }
}
