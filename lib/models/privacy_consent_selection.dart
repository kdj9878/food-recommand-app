import 'consent_document.dart';

/// 로그인 전 화면에서 사용자가 선택한 문서 확인·동의 결과.
class PrivacyConsentSelection {
  /// 현재 문서 [documents]와 선택된 문서 ID [selectedDocumentIds]로 결과 생성.
  const PrivacyConsentSelection({
    required this.documents,
    required this.selectedDocumentIds,
    this.presentationLanguage = 'ko',
  });

  /// 화면에 표시한 현재 개인정보 동의 문서 목록.
  final List<ConsentDocument> documents;

  /// 사용자가 동의한 문서 ID 집합.
  final Set<String> selectedDocumentIds;

  /// 사용자가 확인을 완료한 전문 언어로 이후 비동기 저장 요청을 고정할 값
  final String presentationLanguage;

  /// 가입 요청에 전달할 필수 확인·동의 문서 ID 목록.
  List<String> get requiredDocumentIds => documents
      .where(
        (document) =>
            document.required && selectedDocumentIds.contains(document.id),
      )
      .map((document) => document.id)
      .toList(growable: false);

  /// 로그인 후 저장할 선택 동의 문서 목록.
  List<ConsentDocument> get optionalDocuments =>
      documents.where((document) => !document.required).toList(growable: false);

  /// [document]에 사용자가 동의했는지 여부.
  bool isAgreed(ConsentDocument document) =>
      selectedDocumentIds.contains(document.id);
}
