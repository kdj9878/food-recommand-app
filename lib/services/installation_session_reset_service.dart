import 'package:shared_preferences/shared_preferences.dart';

import '../repositories/auth_session_store.dart';

/// 앱 설치 상태를 보안 저장소와 분리된 일반 설정 저장소에 보관.
abstract interface class InstallationStateStore {
  /// 현재 설치에서 생성한 마커 존재 여부를 반환
  Future<bool> hasInstallationMarker();

  /// 현재 설치를 식별하는 마커를 저장
  Future<void> saveInstallationMarker();
}

/// SharedPreferences에 현재 설치 식별 마커를 보관
class SharedPreferencesInstallationStateStore
    implements InstallationStateStore {
  /// 선택적인 [preferences]를 사용하는 설치 상태 저장소 생성
  SharedPreferencesInstallationStateStore({SharedPreferencesAsync? preferences})
    : _preferences = preferences ?? SharedPreferencesAsync();

  static const _installationMarkerKey = 'app.installation_marker';

  final SharedPreferencesAsync _preferences;

  @override
  Future<bool> hasInstallationMarker() async {
    return await _preferences.getBool(_installationMarkerKey) ?? false;
  }

  @override
  Future<void> saveInstallationMarker() {
    return _preferences.setBool(_installationMarkerKey, true);
  }
}

/// 앱 삭제 후 재설치된 첫 실행에서는 Keychain 등에 남은 세션과 기기 ID를 제거.
class InstallationSessionResetService {
  /// 설치 상태와 인증 세션 저장소를 연결하는 초기화 서비스 생성
  InstallationSessionResetService({
    required InstallationStateStore installationStateStore,
    required AuthSessionStore sessionStore,
  }) : _installationStateStore = installationStateStore,
       _sessionStore = sessionStore;

  final InstallationStateStore _installationStateStore;
  final AuthSessionStore _sessionStore;

  /// 최초 실행이면 이전 설치의 인증 세션과 기기 ID를 초기화한 뒤 마커를 저장
  Future<void> resetSessionIfFirstLaunch() async {
    if (await _installationStateStore.hasInstallationMarker()) {
      return;
    }

    // 세션 삭제가 실패하면 다음 실행에서 다시 시도할 수 있도록 마커를
    // 세션 삭제 완료 후 기록
    await _sessionStore.clearSession();
    await _sessionStore.resetDeviceId();
    await _installationStateStore.saveInstallationMarker();
  }
}
