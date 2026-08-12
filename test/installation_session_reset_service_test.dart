import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/repositories/auth_session_store.dart';
import 'package:recommend_food_app/services/installation_session_reset_service.dart';

void main() {
  test('설치 마커가 없으면 인증 세션과 기기 ID를 초기화하고 마커를 기록한다', () async {
    final installationStore = _MemoryInstallationStateStore();
    final sessionStore = _RecordingSessionStore()
      ..saveAccessToken('access-token');
    await sessionStore.saveRefreshToken('refresh-token');
    final service = InstallationSessionResetService(
      installationStateStore: installationStore,
      sessionStore: sessionStore,
    );

    await service.resetSessionIfFirstLaunch();

    expect(sessionStore.clearSessionCount, 1);
    expect(sessionStore.resetDeviceIdCount, 1);
    expect(sessionStore.accessToken, isNull);
    expect(await sessionStore.readRefreshToken(), isNull);
    expect(installationStore.hasMarker, isTrue);
  });

  test('설치 마커가 있으면 기존 인증 세션을 유지한다', () async {
    final installationStore = _MemoryInstallationStateStore(hasMarker: true);
    final sessionStore = _RecordingSessionStore()
      ..saveAccessToken('access-token');
    await sessionStore.saveRefreshToken('refresh-token');
    final service = InstallationSessionResetService(
      installationStateStore: installationStore,
      sessionStore: sessionStore,
    );

    await service.resetSessionIfFirstLaunch();

    expect(sessionStore.clearSessionCount, 0);
    expect(sessionStore.resetDeviceIdCount, 0);
    expect(sessionStore.accessToken, 'access-token');
    expect(await sessionStore.readRefreshToken(), 'refresh-token');
  });

  test('세션 삭제가 실패하면 설치 마커를 기록하지 않는다', () async {
    final installationStore = _MemoryInstallationStateStore();
    final sessionStore = _RecordingSessionStore(clearSessionFails: true);
    final service = InstallationSessionResetService(
      installationStateStore: installationStore,
      sessionStore: sessionStore,
    );

    await expectLater(service.resetSessionIfFirstLaunch(), throwsStateError);

    expect(installationStore.hasMarker, isFalse);
    expect(sessionStore.resetDeviceIdCount, 0);
  });

  test('기기 ID 초기화가 실패하면 설치 마커를 기록하지 않는다', () async {
    final installationStore = _MemoryInstallationStateStore();
    final sessionStore = _RecordingSessionStore(resetDeviceIdFails: true);
    final service = InstallationSessionResetService(
      installationStateStore: installationStore,
      sessionStore: sessionStore,
    );

    await expectLater(service.resetSessionIfFirstLaunch(), throwsStateError);

    expect(sessionStore.clearSessionCount, 1);
    expect(sessionStore.resetDeviceIdCount, 1);
    expect(installationStore.hasMarker, isFalse);
  });
}

class _MemoryInstallationStateStore implements InstallationStateStore {
  _MemoryInstallationStateStore({this.hasMarker = false});

  bool hasMarker;

  @override
  Future<bool> hasInstallationMarker() async => hasMarker;

  @override
  Future<void> saveInstallationMarker() async {
    hasMarker = true;
  }
}

class _RecordingSessionStore extends MemoryAuthSessionStore {
  _RecordingSessionStore({
    this.clearSessionFails = false,
    this.resetDeviceIdFails = false,
  });

  final bool clearSessionFails;
  final bool resetDeviceIdFails;
  int clearSessionCount = 0;
  int resetDeviceIdCount = 0;

  @override
  Future<void> clearSession() async {
    clearSessionCount += 1;
    if (clearSessionFails) {
      throw StateError('clear failed');
    }
    await super.clearSession();
  }

  @override
  Future<String> resetDeviceId() async {
    resetDeviceIdCount += 1;
    if (resetDeviceIdFails) {
      throw StateError('device ID reset failed');
    }
    return super.resetDeviceId();
  }
}
