import '../models/auth_provider.dart';
import '../models/auth_session.dart';
import '../models/member_recommendation_preferences.dart';
import '../models/sign_up_profile.dart';
import '../models/update_user_profile.dart';
import '../models/user_profile.dart';

/// SSO 로그인과 회원가입을 처리하는 저장소입니다.
abstract interface class AuthRepository {
  /// 저장된 Refresh Token으로 로그인 상태를 복원합니다.
  Future<UserProfile?> restoreSession();

  /// SSO provider로 로그인하고 서버 회원 여부를 조회합니다.
  Future<AuthSession> signInWithProvider(AuthProvider provider);

  /// 신규 SSO 계정을 회원으로 등록합니다.
  Future<UserProfile> signUp(SignUpProfile profile);

  /// 현재 로그인한 회원 프로필을 변경합니다.
  Future<UserProfile> updateProfile(UpdateUserProfile profile);

  /// 현재 로그인한 회원의 추천 음식 조건을 조회합니다.
  Future<MemberRecommendationPreferences> getRecommendationPreferences();

  /// 현재 로그인한 회원의 추천 음식 조건을 변경합니다.
  Future<MemberRecommendationPreferences> updateRecommendationPreferences(
    MemberRecommendationPreferences preferences,
  );

  /// 현재 로그인한 회원과 관련 데이터를 삭제합니다.
  Future<void> deleteAccount();

  /// 현재 인증 세션을 해제합니다.
  Future<void> signOut();
}

/// 인증 과정에서 발생한 사용자 표시용 예외입니다.
class AuthException implements Exception {
  /// 인증 예외를 만듭니다.
  const AuthException(this.message);

  /// 사용자에게 표시할 메시지입니다.
  final String message;

  @override
  String toString() => message;
}

/// 인증 세션 만료를 사용자 흐름에 전달하는 예외
class SessionExpiredAuthException extends AuthException {
  const SessionExpiredAuthException() : super('로그인 세션이 만료되었습니다.');
}

/// 앱 시작 중 기존 로그인 상태를 복원하지 못한 예외
class SessionRestoreException implements Exception {
  const SessionRestoreException(this.message);

  /// 사용자에게 표시할 세션 복원 실패 메시지
  final String message;
}
