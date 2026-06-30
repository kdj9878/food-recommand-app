import '../models/sso_account.dart';

/// 현재 앱 세션의 SSO 계정 정보를 저장합니다.
abstract interface class AuthSessionStore {
  /// 현재 로그인한 SSO 계정을 반환합니다.
  SsoAccount? get currentAccount;

  /// 현재 로그인한 SSO 계정을 저장합니다.
  void saveAccount(SsoAccount account);

  /// 현재 로그인 세션 정보를 삭제합니다.
  void clear();
}

/// 메모리에 현재 로그인 계정을 저장하는 세션 저장소입니다.
class MemoryAuthSessionStore implements AuthSessionStore {
  SsoAccount? _currentAccount;

  @override
  SsoAccount? get currentAccount => _currentAccount;

  @override
  void saveAccount(SsoAccount account) {
    _currentAccount = account;
  }

  @override
  void clear() {
    _currentAccount = null;
  }
}
