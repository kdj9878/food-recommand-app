import '../models/consent_document.dart';
import '../models/optional_consent.dart';

/// 개인정보 동의 문서와 로그인 회원의 선택 동의를 다루는 저장소.
abstract interface class PrivacyConsentRepository {
  /// 현재 시행 중인 개인정보 동의 문서 조회.
  ///
  /// 조회 완료 시 유형별 현재 문서 목록, 시행 중인 문서가 없으면 빈 목록 반환.
  /// 로그인 세션 불필요.
  Future<List<ConsentDocument>> getConsentDocuments();

  /// 현재 선택 동의 문서와 회원의 결정 상태 조회.
  ///
  /// 인증된 회원 기준 조회. 현재 선택 문서가 없으면 빈 목록 반환.
  /// 이전 버전에만 결정한 문서는 현재 문서에 미결정한 상태로 반환.
  Future<List<OptionalConsent>> getOptionalConsents();

  /// 현재 선택 문서에 대한 동의 또는 거부·철회 저장.
  ///
  /// [documentId]는 [getOptionalConsents]에서 반환한 현재 문서 식별자만 허용.
  /// [agreed]가 `true`이면 동의, `false`이면 거부 또는 기존 동의 철회.
  /// 서버 저장 완료 후 변경된 상태 반환.
  /// [presentationLanguage] 지정 시 화면 확인 때의 ko·ja로 요청 언어 고정
  Future<OptionalConsent> updateOptionalConsent({
    required String documentId,
    required bool agreed,
    String? presentationLanguage,
  });
}
