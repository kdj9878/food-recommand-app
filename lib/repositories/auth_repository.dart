import '../models/auth_provider.dart';
import '../models/auth_session.dart';
import '../models/consent_document.dart';
import '../models/member_recommendation_preferences.dart';
import '../models/sign_up_profile.dart';
import '../models/update_user_profile.dart';
import '../models/user_profile.dart';
import 'privacy_consent_repository.dart';
import '../l10n/l10n.dart';

/// SSO 로그인과 회원가입을 처리하는 저장소.
abstract interface class AuthRepository implements PrivacyConsentRepository {
  /// 저장된 Refresh Token으로 로그인 상태를 복원.
  ///
  /// 유효한 세션이 없으면 `null`, 복원되면 회원 프로필을 반환. 저장된
  /// 세션이 있지만 복구할 수 없으면 [SessionRestoreException]을 던질 수 있음.
  Future<UserProfile?> restoreSession();

  /// 현재 회원이 서비스 이용 전에 다시 동의해야 하는 중요 필수 문서를 조회.
  Future<List<ConsentDocument>> getPendingRequiredConsents();

  /// 화면에서 확인한 현재 중요 필수 문서 전체에 동의.
  ///
  /// [documentIds]가 서버의 현재 재동의 대상과 정확히 일치하지 않으면
  /// [AuthException]을 던질 수 있음.
  Future<void> agreeToRequiredConsents(Iterable<String> documentIds);

  /// [provider]의 SSO 인증을 수행하고 서버 회원 여부가 담긴 세션을 반환.
  ///
  /// 사용자가 인증을 취소하거나 인증에 실패하면 [AuthException]을 던질 수 있음.
  Future<AuthSession> signInWithProvider(AuthProvider provider);

  /// [profile]의 신규 SSO 계정을 등록하고 생성된 회원 프로필을 반환.
  Future<UserProfile> signUp(SignUpProfile profile);

  /// 현재 회원의 선택 Google 프로필 값을 [profile]로 변경하고 결과를 반환.
  Future<UserProfile> updateProfile(UpdateUserProfile profile);

  /// Google 프로필 선택 동의 상태에 따라 성별·출생연도를 동기화하거나 삭제.
  ///
  /// [agreed]가 참이면 Google 추가 권한 요청 후 People API 값을 저장하고,
  /// 거짓이면 서버에 저장된 두 값을 삭제.
  Future<UserProfile> applyGoogleProfileConsent({
    required UserProfile currentProfile,
    required bool agreed,
  });

  /// 현재 로그인한 회원의 추천 음식 조건을 조회.
  Future<MemberRecommendationPreferences> getRecommendationPreferences();

  /// 현재 회원의 추천 음식 조건을 [preferences]로 변경.
  ///
  /// 서버에 최종 반영된 추천 조건을 반환.
  Future<MemberRecommendationPreferences> updateRecommendationPreferences(
    MemberRecommendationPreferences preferences,
  );

  /// 현재 로그인한 회원과 관련 데이터를 삭제하고 로컬 세션도 정리.
  ///
  /// 서버 탈퇴와 로컬 정리가 끝나면 완료.
  Future<void> deleteAccount();

  /// 서버 로그아웃을 시도한 뒤 로컬 인증 세션을 해제.
  ///
  /// 로컬 세션 정리가 끝나면 완료.
  Future<void> signOut();
}

/// 인증 과정에서 발생한 사용자 표시용 예외.
class AuthException implements Exception {
  /// 사용자 표시용 [message]를 포함하는 인증 예외 생성
  const AuthException(this.message);

  /// 사용자에게 표시할 메시지.
  final String message;

  @override
  String toString() => message;
}

/// 사용자가 SSO 인증 화면을 직접 닫아 흐름이 종료된 예외.
class AuthCanceledException extends AuthException {
  /// 사용자 안내 없이 인증 화면으로 돌아가기 위한 취소 예외 생성
  const AuthCanceledException() : super('');

  @override
  String get message => appL10n.loginCancelled;
}

/// 인증 세션 만료를 사용자 흐름에 전달하는 예외
class SessionExpiredAuthException extends AuthException {
  /// 고정된 세션 만료 메시지를 사용하는 인증 예외 생성
  const SessionExpiredAuthException() : super('');

  @override
  String get message => appL10n.loginRequiredAgain;
}

/// 앱 시작 중 기존 로그인 상태를 복원하지 못한 예외
class SessionRestoreException implements Exception {
  /// 사용자 표시용 [message]를 포함하는 세션 복원 예외 생성
  const SessionRestoreException(this.message);

  /// 사용자에게 표시할 세션 복원 실패 메시지
  final String message;
}
