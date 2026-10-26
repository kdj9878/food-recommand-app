import 'package:shared_preferences/shared_preferences.dart';

/// 수동 전송 모드의 Crashlytics SDK 경계
abstract interface class CrashDiagnosticsClient {
  /// 자동 수집 비활성화 및 이전 실행의 저장된 설정 덮어쓰기
  Future<void> disableAutomaticCollection();

  /// SDK가 아직 전송 처리하지 않은 보고서 존재 여부 확인
  Future<bool> checkForUnsentReports();

  /// 기존 보고서를 전송 처리에 명시적으로 전달
  ///
  /// 완료는 서버 수신이나 이후 철회에 따른 취소를 보장하지 않음
  Future<void> sendUnsentReports();

  /// SDK의 수동 모드에서 관리하는 미전송 보고서 삭제 요청
  Future<void> deleteUnsentReports();
}

/// 이전 실행 전체가 진단 보고서 전송 대상이었는지 보관하는 저장소
abstract interface class CrashDiagnosticsSessionStore {
  /// 이전 실행에서 동의가 유지된 보고서만 전송 대상으로 판정
  Future<bool> readEligibleSession();

  /// 현재 실행의 적격 여부를 다음 실행에 반영할 때까지 저장
  Future<void> writeEligibleSession(bool eligible);
}

/// 식별자 없이 이전 실행의 동의 적격 여부만 저장
class SharedPreferencesCrashDiagnosticsSessionStore
    implements CrashDiagnosticsSessionStore {
  /// 선택적인 [preferences]를 사용하는 동의 실행 마커 저장소 생성
  SharedPreferencesCrashDiagnosticsSessionStore({
    SharedPreferencesAsync? preferences,
  }) : _preferences = preferences ?? SharedPreferencesAsync();

  static const _key = 'crash_diagnostics.manual_session_eligible.v1';
  final SharedPreferencesAsync _preferences;

  @override
  Future<bool> readEligibleSession() async =>
      await _preferences.getBool(_key) ?? false;

  @override
  Future<void> writeEligibleSession(bool eligible) =>
      _preferences.setBool(_key, eligible);
}

/// 동의 복원 후 이전 실행의 보고서를 한 번만 전송·삭제하는 제어기
///
/// 자동 수집은 항상 비활성화. 미동의·로그아웃을 포함한 실행은 다음 전송 대상에서 제외.
/// 이미 SDK에 전달한 전송 대기열의 취소는 대상에서 제외
class CrashDiagnosticsConsentController {
  /// SDK 경계 [client]와 실행 간 동의 근거 [store]를 사용하는 제어기 생성
  CrashDiagnosticsConsentController(this.client, this.store);

  /// 수동 전송을 수행하는 SDK 경계
  final CrashDiagnosticsClient client;

  /// SDK 보고서와 분리된 이전 실행의 동의 근거
  final CrashDiagnosticsSessionStore store;
  Future<void>? _initialization;
  Future<bool>? _unsentReports;
  Future<void> _pending = Future<void>.value();
  bool _previousSessionEligible = false;
  bool _reportsDecided = false;
  bool _sessionInvalidated = false;
  int _revision = 0;

  /// 자동 수집을 끄고 이전 실행의 적격 여부를 읽은 뒤 현재 실행을 기본 차단
  ///
  /// 서버 동의 조회 전에는 보고서를 전송하거나 삭제하지 않으며 중복 호출은 재사용
  Future<void> initialize() => _initialization ??= _initialize();

  Future<void> _initialize() async {
    await client.disableAutomaticCollection();
    _previousSessionEligible = await store.readEligibleSession();
    await store.writeEligibleSession(false);
  }

  /// 서버에서 확인한 [enabled]를 적용하고 이전 보고서의 전송·삭제를 한 번 결정
  ///
  /// 이전 실행과 현재 동의가 모두 적격일 때만 전송. 한 번이라도 미동의·로그아웃이면
  /// 현재 실행의 보고서는 재동의해도 다음 실행에서 폐기. 비동기 확인 중 철회는 전송 차단.
  /// 저장소·SDK 오류는 호출자에게 전달하며 후속 철회 작업은 계속 실행 가능
  Future<void> apply(bool enabled) {
    final revision = ++_revision;
    if (!enabled) {
      _sessionInvalidated = true;
    }
    final operation = _pending.then((_) async {
      await initialize();
      await store.writeEligibleSession(false);
      if (revision != _revision) {
        return;
      }
      if (!_reportsDecided) {
        // 네이티브 보고서 조회 API는 실행당 한 번만 호출 가능
        final hasReports = await (_unsentReports ??= client
            .checkForUnsentReports());
        if (revision != _revision) {
          return;
        }
        if (hasReports) {
          // SDK의 보고서 결정은 실행당 한 번이므로 실패 후에도 자동 재전송 금지
          _reportsDecided = true;
          try {
            if (enabled && _previousSessionEligible && !_sessionInvalidated) {
              await client.sendUnsentReports();
            } else {
              await client.deleteUnsentReports();
            }
          } catch (_) {
            // 정리 실패 보고서가 다음 실행의 동의 마커로 전송되는 상황 방지
            _sessionInvalidated = true;
            rethrow;
          }
        } else {
          _reportsDecided = true;
        }
      }
      if (revision == _revision && enabled && !_sessionInvalidated) {
        await store.writeEligibleSession(true);
      }
    });
    _pending = operation.then<void>(
      (_) {},
      onError: (Object _, StackTrace _) {},
    );
    return operation;
  }
}
