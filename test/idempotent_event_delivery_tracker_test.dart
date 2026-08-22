import 'dart:async';

import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/utils/idempotent_event_delivery_tracker.dart';

void main() {
  test('실패한 행동은 같은 이벤트 ID로 재시도', () async {
    var generatedCount = 0;
    final sentEventIds = <String>[];
    final tracker = IdempotentEventDeliveryTracker<int>(
      eventIdGenerator: () => 'event-${++generatedCount}',
    );

    await expectLater(
      tracker.deliver(0, (eventId) async {
        sentEventIds.add(eventId);
        throw StateError('network failure');
      }),
      throwsStateError,
    );
    await tracker.deliver(0, (eventId) async {
      sentEventIds.add(eventId);
    });
    await tracker.deliver(0, (eventId) async {
      sentEventIds.add(eventId);
    });

    expect(sentEventIds, ['event-1', 'event-1']);
    expect(generatedCount, 1);
  });

  test('같은 행동의 동시 전송은 한 요청만 실행', () async {
    final completer = Completer<void>();
    var sendCount = 0;
    final tracker = IdempotentEventDeliveryTracker<int>(
      eventIdGenerator: () => 'event-id',
    );

    final first = tracker.deliver(0, (_) async {
      sendCount += 1;
      await completer.future;
    });
    final duplicate = tracker.deliver(0, (_) async {
      sendCount += 1;
    });
    completer.complete();
    await Future.wait([first, duplicate]);

    expect(sendCount, 1);
  });

  test('이전 범위의 지연 응답이 새 범위 완료 상태를 변경하지 않음', () async {
    final firstCompleter = Completer<void>();
    var generatedCount = 0;
    final sentEventIds = <String>[];
    final tracker = IdempotentEventDeliveryTracker<int>(
      eventIdGenerator: () => 'event-${++generatedCount}',
    );

    final previous = tracker.deliver(0, (eventId) async {
      sentEventIds.add(eventId);
      await firstCompleter.future;
    });
    tracker.clear();
    await tracker.deliver(0, (eventId) async {
      sentEventIds.add(eventId);
    });
    firstCompleter.complete();
    await previous;
    await tracker.deliver(0, (eventId) async {
      sentEventIds.add(eventId);
    });

    expect(sentEventIds, ['event-1', 'event-2']);
  });
}
