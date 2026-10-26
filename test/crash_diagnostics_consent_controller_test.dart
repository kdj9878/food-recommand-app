import 'dart:async';
import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/services/crash_diagnostics_consent_controller.dart';
import 'package:shared_preferences_platform_interface/shared_preferences_async_platform_interface.dart';
import 'package:shared_preferences_platform_interface/in_memory_shared_preferences_async.dart';

void main() {
  test('동의 설정 후 재시작한 실행의 충돌은 다음 시작에서 전송 대상으로 판정', () async {
    final store = _Store(false);
    final setup = CrashDiagnosticsConsentController(
      _Client()..hasReports = false,
      store,
    );
    await setup.apply(false);
    await setup.apply(true);
    expect(store.eligible, isFalse);

    final crashRun = CrashDiagnosticsConsentController(
      _Client()..hasReports = false,
      store,
    );
    await crashRun.apply(true);
    expect(store.eligible, isTrue);

    final uploadClient = _Client();
    final uploadRun = CrashDiagnosticsConsentController(uploadClient, store);
    await uploadRun.apply(true);
    expect(uploadClient.calls, ['disable', 'check', 'send']);
  });
  test('초기화는 자동 수집을 끄고 동의 복원 전에는 전송·삭제하지 않음', () async {
    final client = _Client();
    final store = _Store(true);
    final controller = CrashDiagnosticsConsentController(client, store);
    await controller.initialize();
    await controller.initialize();
    expect(client.calls, ['disable']);
    expect(store.eligible, isFalse);
  });
  test('이전 실행과 현재 동의가 유효할 때만 한 번 전송', () async {
    final client = _Client();
    final store = _Store(true);
    final controller = CrashDiagnosticsConsentController(client, store);
    await controller.apply(true);
    await controller.apply(true);
    expect(client.calls, ['disable', 'check', 'send']);
    expect(store.eligible, isTrue);
  });
  test('이전 실행의 동의 근거가 없으면 현재 동의했어도 과거 보고서 폐기', () async {
    final client = _Client();
    final store = _Store(false);
    await CrashDiagnosticsConsentController(client, store).apply(true);
    expect(client.calls, ['disable', 'check', 'delete']);
    expect(store.eligible, isTrue);
  });
  test('미동의 후 재동의해도 같은 실행은 전송 대상에서 제외', () async {
    final client = _Client();
    final store = _Store(true);
    final controller = CrashDiagnosticsConsentController(client, store);
    await controller.apply(false);
    await controller.apply(true);
    expect(client.calls, ['disable', 'check', 'delete']);
    expect(store.eligible, isFalse);
  });
  test('보고서 없는 실행도 철회하면 적격 해제하고 다음 실행에서 과거 보고서 폐기', () async {
    final client = _Client()..hasReports = false;
    final store = _Store(true);
    final controller = CrashDiagnosticsConsentController(client, store);
    await controller.apply(true);
    expect(store.eligible, isTrue);
    await controller.apply(false);
    await controller.apply(true);
    expect(store.eligible, isFalse);
    expect(client.calls, ['disable', 'check']);
    final next = _Client();
    await CrashDiagnosticsConsentController(next, store).apply(true);
    expect(next.calls.last, 'delete');
  });
  test('조회 실패로 동의를 복원하지 못한 실행은 다음 전송 대상에서 제외', () async {
    final store = _Store(true);
    await CrashDiagnosticsConsentController(_Client(), store).initialize();
    final next = _Client();
    await CrashDiagnosticsConsentController(next, store).apply(true);
    expect(next.calls.last, 'delete');
  });
  test('미동의 보고서 삭제 실패 후 동의를 재적용해도 전송 적격으로 복구하지 않음', () async {
    final client = _Client()..failAt = 'delete';
    final store = _Store(false);
    final controller = CrashDiagnosticsConsentController(client, store);
    await expectLater(controller.apply(true), throwsStateError);
    client.failAt = null;
    await controller.apply(true);
    expect(store.eligible, isFalse);
    expect(client.calls, ['disable', 'check', 'delete']);
  });
  test('보고서 조회 대기 중 철회하면 오래된 동의로 전송하지 않음', () async {
    final started = Completer<void>();
    final response = Completer<bool>();
    final client = _Client()
      ..check = () {
        if (!started.isCompleted) started.complete();
        return response.future;
      };
    final store = _Store(true);
    final controller = CrashDiagnosticsConsentController(client, store);
    final grant = controller.apply(true);
    await started.future;
    final revoke = controller.apply(false);
    response.complete(true);
    await Future.wait([grant, revoke]);
    expect(client.calls, ['disable', 'check', 'delete']);
    expect(store.eligible, isFalse);
  });
  test('겹친 상태 변경은 가장 최근 결정만 적용', () async {
    final client = _Client();
    final store = _Store(true);
    final controller = CrashDiagnosticsConsentController(client, store);
    await Future.wait([controller.apply(true), controller.apply(false)]);
    expect(client.calls, ['disable', 'check', 'delete']);
  });
  for (final failure in ['disable', 'check', 'send', 'delete', 'write']) {
    test('$failure 오류 시 전송 적격성을 남기지 않고 실패 전달', () async {
      final client = _Client()..failAt = failure;
      final store = _Store(failure != 'delete')..failWrite = failure == 'write';
      final controller = CrashDiagnosticsConsentController(client, store);
      await expectLater(
        controller.apply(failure != 'delete'),
        throwsStateError,
      );
      if (failure == 'check') {
        await expectLater(controller.apply(false), throwsStateError);
        expect(client.calls, ['disable', 'check']);
        expect(store.eligible, isFalse);
      } else if (failure != 'disable' && failure != 'write') {
        expect(store.eligible, isFalse);
        client.failAt = null;
        await controller.apply(false);
        expect(store.eligible, isFalse);
        expect(
          client.calls.where((call) => call == 'send').length,
          failure == 'send' ? 1 : 0,
        );
      } else {
        expect(client.calls.contains('send'), isFalse);
      }
    });
  }
  test('로컬 저장소는 기본 미적격이며 실행 사이에 상태 보존', () async {
    SharedPreferencesAsyncPlatform.instance =
        InMemorySharedPreferencesAsync.empty();
    final store = SharedPreferencesCrashDiagnosticsSessionStore();
    expect(await store.readEligibleSession(), isFalse);
    await store.writeEligibleSession(true);
    expect(
      await SharedPreferencesCrashDiagnosticsSessionStore()
          .readEligibleSession(),
      isTrue,
    );
    await store.writeEligibleSession(false);
    expect(await store.readEligibleSession(), isFalse);
  });
}

class _Store implements CrashDiagnosticsSessionStore {
  _Store(this.eligible);
  bool eligible;
  bool failWrite = false;
  @override
  Future<bool> readEligibleSession() async => eligible;
  @override
  Future<void> writeEligibleSession(bool eligible) async {
    if (failWrite) throw StateError('write failed');
    this.eligible = eligible;
  }
}

class _Client implements CrashDiagnosticsClient {
  final calls = <String>[];
  bool hasReports = true;
  String? failAt;
  Future<bool> Function()? check;
  void _call(String name) {
    calls.add(name);
    if (failAt == name) throw StateError('$name failed');
  }

  @override
  Future<void> disableAutomaticCollection() async => _call('disable');
  @override
  Future<bool> checkForUnsentReports() async {
    _call('check');
    return check != null ? await check!() : hasReports;
  }

  @override
  Future<void> deleteUnsentReports() async => _call('delete');
  @override
  Future<void> sendUnsentReports() async => _call('send');
}
