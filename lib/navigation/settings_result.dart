import '../models/user_profile.dart';

/// 설정 화면에서 이전 화면으로 전달하는 결과.
sealed class SettingsResult {
  const SettingsResult();
}

/// 프로필 변경이 완료된 결과.
final class SettingsProfileUpdated extends SettingsResult {
  /// 변경된 [profile]을 포함하는 설정 결과 생성
  const SettingsProfileUpdated(this.profile);

  /// 변경 완료된 최신 회원 프로필
  final UserProfile profile;
}

/// 회원 탈퇴가 완료된 결과.
final class SettingsAccountDeleted extends SettingsResult {
  /// 회원 탈퇴 완료 설정 결과 생성
  const SettingsAccountDeleted();
}
