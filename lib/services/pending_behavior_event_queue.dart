import 'dart:convert';

import 'package:shared_preferences/shared_preferences.dart';

/// 임시 보관하는 행동 이벤트 종류
enum PendingBehaviorEventType {
  /// 확정 검색 결과 목록에서 음식을 선택한 이벤트
  foodSearchSelection,

  /// 개인화 추천 결과 목록에서 음식을 선택한 이벤트
  recommendationSelection,
}

/// 아직 서버에 전달되지 않은 선택 행동 이벤트
class PendingBehaviorEvent {
  const PendingBehaviorEvent({
    required this.type,
    required this.contextId,
    required this.eventId,
    required this.foodId,
    required this.position,
    required this.createdAt,
    this.attemptCount = 0,
  });

  /// 서버에 전달할 행동 이벤트 종류
  final PendingBehaviorEventType type;

  /// 검색 세션 또는 추천 노출을 식별하는 ID
  final String contextId;

  /// 중복 저장을 방지하기 위한 멱등 이벤트 ID
  final String eventId;

  /// 사용자가 선택한 음식 ID
  final String foodId;

  /// 결과 목록에서 선택한 음식의 위치
  final int position;

  /// 행동 이벤트가 최초로 생성된 시각
  final DateTime createdAt;

  /// 서버 전송에 실패한 누적 횟수
  final int attemptCount;

  PendingBehaviorEvent incrementAttempt() => PendingBehaviorEvent(
    type: type,
    contextId: contextId,
    eventId: eventId,
    foodId: foodId,
    position: position,
    createdAt: createdAt,
    attemptCount: attemptCount + 1,
  );

  Map<String, Object> toJson() => {
    'type': type.name,
    'contextId': contextId,
    'eventId': eventId,
    'foodId': foodId,
    'position': position,
    'createdAt': createdAt.toUtc().toIso8601String(),
    'attemptCount': attemptCount,
  };

  static PendingBehaviorEvent? fromJson(Object? value) {
    if (value is! Map<String, Object?>) {
      return null;
    }
    final type = PendingBehaviorEventType.values
        .where((candidate) => candidate.name == value['type'])
        .firstOrNull;
    final contextId = value['contextId'];
    final eventId = value['eventId'];
    final foodId = value['foodId'];
    final position = value['position'];
    final createdAt = DateTime.tryParse(value['createdAt'] as String? ?? '');
    final attemptCount = value['attemptCount'];
    if (type == null ||
        contextId is! String ||
        eventId is! String ||
        foodId is! String ||
        position is! int ||
        createdAt == null ||
        attemptCount is! int) {
      return null;
    }
    return PendingBehaviorEvent(
      type: type,
      contextId: contextId,
      eventId: eventId,
      foodId: foodId,
      position: position,
      createdAt: createdAt,
      attemptCount: attemptCount,
    );
  }
}

/// 미전송 행동 이벤트 목록의 영속화 경계
abstract interface class PendingBehaviorEventStore {
  Future<List<PendingBehaviorEvent>> read();

  Future<void> write(List<PendingBehaviorEvent> events);

  Future<void> clear();
}

/// SharedPreferences에 미전송 행동 이벤트를 JSON으로 보관
class SharedPreferencesPendingBehaviorEventStore
    implements PendingBehaviorEventStore {
  SharedPreferencesPendingBehaviorEventStore({
    Future<SharedPreferences> Function()? preferencesProvider,
  }) : _preferencesProvider =
           preferencesProvider ?? SharedPreferences.getInstance;

  static const _storageKey = 'pending_behavior_events';
  final Future<SharedPreferences> Function() _preferencesProvider;

  @override
  Future<List<PendingBehaviorEvent>> read() async {
    final encoded = (await _preferencesProvider()).getString(_storageKey);
    if (encoded == null) {
      return [];
    }
    try {
      final decoded = jsonDecode(encoded);
      if (decoded is! List<Object?>) {
        return [];
      }
      return decoded
          .map(PendingBehaviorEvent.fromJson)
          .whereType<PendingBehaviorEvent>()
          .toList();
    } on FormatException {
      return [];
    }
  }

  @override
  Future<void> write(List<PendingBehaviorEvent> events) async {
    await (await _preferencesProvider()).setString(
      _storageKey,
      jsonEncode(events.map((event) => event.toJson()).toList()),
    );
  }

  @override
  Future<void> clear() async {
    await (await _preferencesProvider()).remove(_storageKey);
  }
}

/// 프로세스 수명 동안만 이벤트를 보관하는 기본 저장소
class MemoryPendingBehaviorEventStore implements PendingBehaviorEventStore {
  List<PendingBehaviorEvent> _events = [];

  @override
  Future<List<PendingBehaviorEvent>> read() async => List.of(_events);

  @override
  Future<void> write(List<PendingBehaviorEvent> events) async {
    _events = List.of(events);
  }

  @override
  Future<void> clear() async {
    _events = [];
  }
}

/// 미전송 이벤트의 보관, 재시도 횟수, 만료를 관리
class PendingBehaviorEventQueue {
  PendingBehaviorEventQueue({
    PendingBehaviorEventStore? store,
    this.retention = const Duration(days: 1),
    this.maxAttempts = 5,
    DateTime Function()? now,
  }) : assert(retention > Duration.zero),
       assert(maxAttempts > 0),
       _store = store ?? MemoryPendingBehaviorEventStore(),
       _now = now ?? DateTime.now;

  final PendingBehaviorEventStore _store;

  /// 미전송 이벤트를 로컬에 유지하는 최대 기간
  final Duration retention;

  /// 이벤트를 폐기하기 전까지 허용하는 최대 전송 시도 횟수
  final int maxAttempts;
  final DateTime Function() _now;
  Future<void> _pendingOperation = Future.value();

  /// 이벤트를 중복 없이 보관
  Future<void> enqueue(PendingBehaviorEvent event) => _serialize(() async {
    final events = await _activeEvents();
    if (events.any((candidate) => candidate.eventId == event.eventId)) {
      return;
    }
    await _store.write([...events, event]);
  });

  /// 전송 성공한 이벤트를 제거
  Future<void> remove(String eventId) => _serialize(() async {
    final events = await _activeEvents();
    await _store.write(
      events.where((event) => event.eventId != eventId).toList(),
    );
  });

  /// 전송 실패 횟수를 올리고 한도에 도달한 이벤트를 폐기
  Future<void> recordFailure(String eventId) => _serialize(() async {
    final events = await _activeEvents();
    await _store.write(
      events
          .map(
            (event) =>
                event.eventId == eventId ? event.incrementAttempt() : event,
          )
          .where((event) => event.attemptCount < maxAttempts)
          .toList(),
    );
  });

  /// 현재 전송 가능한 이벤트를 반환하며 만료 데이터도 함께 정리
  Future<List<PendingBehaviorEvent>> pendingEvents() => _serialize(() async {
    final events = await _activeEvents();
    await _store.write(events);
    return events;
  });

  /// 로그아웃이나 회원 탈퇴 시 회원 행동 데이터를 모두 제거
  Future<void> clear() => _serialize(_store.clear);

  Future<List<PendingBehaviorEvent>> _activeEvents() async {
    final expiresAfter = _now().toUtc().subtract(retention);
    return (await _store.read())
        .where(
          (event) =>
              event.createdAt.toUtc().isAfter(expiresAfter) &&
              event.attemptCount < maxAttempts,
        )
        .toList();
  }

  Future<T> _serialize<T>(Future<T> Function() operation) {
    final result = _pendingOperation.then((_) => operation());
    _pendingOperation = result.then<void>((_) {}, onError: (_, _) {});
    return result;
  }
}
