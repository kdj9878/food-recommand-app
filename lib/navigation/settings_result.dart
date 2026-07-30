import '../models/user_profile.dart';

/// 설정 화면에서 이전 화면으로 전달하는 결과입니다.
sealed class SettingsResult {
  const SettingsResult();
}

/// 프로필 변경이 완료된 결과입니다.
final class SettingsProfileUpdated extends SettingsResult {
  const SettingsProfileUpdated(this.profile);

  /// 변경 완료된 최신 회원 프로필
  final UserProfile profile;
}

/// 회원 탈퇴가 완료된 결과입니다.
final class SettingsAccountDeleted extends SettingsResult {
  const SettingsAccountDeleted();
}
