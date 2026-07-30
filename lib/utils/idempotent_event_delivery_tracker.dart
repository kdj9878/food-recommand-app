import 'event_id_generator.dart';

/// 같은 행동 키의 이벤트 전송에 동일한 멱등 ID를 재사용합니다.
class IdempotentEventDeliveryTracker<K> {
  /// 행동별 이벤트 ID를 생성하는 전송 추적기를 구성
  IdempotentEventDeliveryTracker({String Function()? eventIdGenerator})
    : _eventIdGenerator = eventIdGenerator ?? generateEventId;

  final String Function() _eventIdGenerator;
  final Map<K, String> _eventIds = {};
  final Map<K, int> _inFlightGenerations = {};
  final Set<K> _completed = {};
  int _generation = 0;

  /// 완료되거나 전송 중인 행동은 생략하고, 실패한 행동은 기존 ID로 재시도합니다.
  Future<void> deliver(
    K key,
    Future<void> Function(String eventId) send,
  ) async {
    if (_completed.contains(key) || _inFlightGenerations.containsKey(key)) {
      return;
    }
    final generation = _generation;
    _inFlightGenerations[key] = generation;
    final eventId = _eventIds.putIfAbsent(key, _eventIdGenerator);
    try {
      await send(eventId);
      if (_generation == generation) {
        _completed.add(key);
      }
    } finally {
      if (_inFlightGenerations[key] == generation) {
        _inFlightGenerations.remove(key);
      }
    }
  }

  /// 새로운 응답 범위를 시작할 때 이전 행동의 전송 상태를 제거합니다.
  void clear() {
    _generation += 1;
    _eventIds.clear();
    _inFlightGenerations.clear();
    _completed.clear();
  }
}
