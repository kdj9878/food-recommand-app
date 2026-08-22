import 'consent_type.dart';

/// 현재 선택 개인정보 동의 문서와 회원의 결정 상태.
class OptionalConsent {
  /// 현재 선택 동의 문서와 회원의 결정 상태 생성.
  ///
  /// [documentId]는 이후 상태 변경에 사용하는 현재 문서 식별자.
  /// [agreed]는 현재 문서에 대한 유효한 동의 여부이며, 미결정 상태의
  /// [decidedAt]은 `null`.
  const OptionalConsent({
    required this.documentId,
    required this.type,
    required this.version,
    required this.title,
    required this.contentUrl,
    required this.effectiveAt,
    required this.agreed,
    this.decidedAt,
  });

  /// 선택 동의 변경에 사용할 현재 문서 식별자.
  final String documentId;

  /// 선택 동의 문서 유형.
  final ConsentType type;

  /// 현재 문서 버전.
  final String version;

  /// 화면에 표시할 문서 제목.
  final String title;

  /// 문서 전문을 확인할 HTTPS URL.
  final Uri contentUrl;

  /// 현재 문서 시행 시각.
  final DateTime effectiveAt;

  /// 현재 문서에 동의했는지 여부.
  final bool agreed;

  /// 현재 문서에 마지막 결정을 기록한 시각.
  final DateTime? decidedAt;
}
