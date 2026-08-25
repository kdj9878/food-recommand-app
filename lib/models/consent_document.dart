import 'consent_type.dart';

/// 신규 회원의 필수 확인·선택 동의 화면에 표시할 개인정보 문서.
class ConsentDocument {
  /// 서버가 현재 시행 중인 것으로 반환한 개인정보 동의 문서 생성.
  ///
  /// [id]와 [version]은 사용자가 확인한 정확한 문서 식별값.
  /// [required]는 가입·이용의 필수 여부, [effectiveAt]은 문서 시행 시각,
  /// [contentUrl]은 문서 전문을 확인할 HTTPS URL.
  const ConsentDocument({
    required this.id,
    required this.type,
    required this.version,
    required this.title,
    required this.required,
    required this.effectiveAt,
    required this.contentUrl,
  });

  /// 확인 또는 동의 결정에 사용할 정확한 문서 버전 식별자.
  final String id;

  /// 동의 또는 고지 문서 유형.
  final ConsentType type;

  /// 유형별 문서 버전.
  final String version;

  /// 화면에 표시할 문서 제목.
  final String title;

  /// 가입·이용에 필수인 문서인지 여부.
  final bool required;

  /// 문서 시행 시각.
  final DateTime effectiveAt;

  /// 문서 전문을 확인할 HTTPS URL.
  final Uri contentUrl;
}
