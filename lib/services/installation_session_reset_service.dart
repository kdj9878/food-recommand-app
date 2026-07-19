import 'package:shared_preferences/shared_preferences.dart';

import '../repositories/auth_session_store.dart';

/// 앱 설치 상태를 보안 저장소와 분리된 일반 설정 저장소에 보관합니다.
abstract interface class InstallationStateStore {
  Future<bool> hasInstallationMarker();

  Future<void> saveInstallationMarker();
}

class SharedPreferencesInstallationStateStore
    implements InstallationStateStore {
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

/// 앱 삭제 후 재설치된 첫 실행에서는 Keychain 등에 남은 세션을 제거합니다.
class InstallationSessionResetService {
  InstallationSessionResetService({
    required InstallationStateStore installationStateStore,
    required AuthSessionStore sessionStore,
  }) : _installationStateStore = installationStateStore,
       _sessionStore = sessionStore;

  final InstallationStateStore _installationStateStore;
  final AuthSessionStore _sessionStore;

  Future<void> resetSessionIfFirstLaunch() async {
    if (await _installationStateStore.hasInstallationMarker()) {
      return;
    }

    // 세션 삭제가 실패하면 다음 실행에서 다시 시도할 수 있도록 마커를
    // 세션 삭제가 완료된 뒤에 기록합니다.
    await _sessionStore.clearSession();
    await _installationStateStore.saveInstallationMarker();
  }
}
