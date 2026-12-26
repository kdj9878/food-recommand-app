import 'sso_account.dart';

/// SSO 회원가입 시 서버에 전달할 프로필.
class SignUpProfile {
  /// 회원가입 프로필을 생성
  const SignUpProfile({
    required this.account,
    required this.requiredConsentDocumentIds,
    this.presentationLanguage,
  });

  /// 가입할 SSO 계정.
  final SsoAccount account;

  /// 사용자가 확인하거나 동의한 현재 필수 문서 ID 목록.
  final List<String> requiredConsentDocumentIds;

  /// 필수 전문을 확인한 언어. 미지정 시 가입 요청 시작 시점의 앱 언어 사용
  final String? presentationLanguage;
}
