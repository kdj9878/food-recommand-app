import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/services/pending_behavior_event_queue.dart';

void main() {
  test('같은 eventId는 한 번만 보관하고 성공 시 제거', () async {
    final queue = PendingBehaviorEventQueue(now: () => _fixedNow);
    final event = _event();

    await queue.enqueue(event);
    await queue.enqueue(event);

    expect(await queue.pendingEvents(), hasLength(1));

    await queue.remove(event.eventId);

    expect(await queue.pendingEvents(), isEmpty);
  });

  test('실패 횟수가 한도에 도달하면 이벤트를 폐기', () async {
    final queue = PendingBehaviorEventQueue(
      maxAttempts: 2,
      now: () => _fixedNow,
    );
    final event = _event();
    await queue.enqueue(event);

    await queue.recordFailure(event.eventId);
    expect((await queue.pendingEvents()).single.attemptCount, 1);

    await queue.recordFailure(event.eventId);

    expect(await queue.pendingEvents(), isEmpty);
  });

  test('보존 기간이 지난 이벤트를 조회할 때 정리', () async {
    final now = DateTime.utc(2026, 7, 30);
    final store = MemoryPendingBehaviorEventStore();
    final queue = PendingBehaviorEventQueue(
      store: store,
      retention: const Duration(days: 1),
      now: () => now,
    );
    await store.write([
      _event(createdAt: now.subtract(const Duration(days: 2))),
      _event(eventId: 'active', createdAt: now),
    ]);

    final events = await queue.pendingEvents();

    expect(events.single.eventId, 'active');
    expect((await store.read()).single.eventId, 'active');
  });

  test('clear는 보관된 회원 행동 이벤트를 모두 제거', () async {
    final queue = PendingBehaviorEventQueue(now: () => _fixedNow);
    await queue.enqueue(_event());

    await queue.clear();

    expect(await queue.pendingEvents(), isEmpty);
  });
}

final _fixedNow = DateTime.utc(2026, 7, 30);

PendingBehaviorEvent _event({
  String eventId = 'event-id',
  DateTime? createdAt,
}) => PendingBehaviorEvent(
  type: PendingBehaviorEventType.foodSearchSelection,
  contextId: 'search-session-id',
  eventId: eventId,
  foodId: '42',
  position: 1,
  createdAt: createdAt ?? _fixedNow,
);
