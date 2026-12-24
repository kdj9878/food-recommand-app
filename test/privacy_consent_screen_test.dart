import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/models/consent_document.dart';
import 'package:recommend_food_app/models/consent_type.dart';
import 'package:recommend_food_app/models/optional_consent.dart';
import 'package:recommend_food_app/models/privacy_consent_selection.dart';
import 'package:recommend_food_app/repositories/auth_repository.dart';
import 'package:recommend_food_app/repositories/privacy_consent_repository.dart';
import 'package:recommend_food_app/screens/privacy_consent_screen.dart';

void main() {
  test('필수 문서 ID는 사용자가 실제 선택한 문서만 반환', () {
    final selection = PrivacyConsentSelection(
      documents: [
        ConsentDocument(
          id: 'terms-v1',
          type: ConsentType.serviceTerms,
          version: 'terms-v1',
          title: '서비스 이용약관',
          required: true,
          effectiveAt: DateTime.utc(2026),
          contentUrl: Uri.parse('https://example.com/terms'),
        ),
      ],
      selectedDocumentIds: const {'history-v1'},
    );

    expect(selection.requiredDocumentIds, isEmpty);
  });

  testWidgets('약관 동의와 처리방침 확인을 모두 선택해야 가입 단계로 진행', (tester) async {
    PrivacyConsentSelection? result;

    await tester.pumpWidget(
      MaterialApp(
        home: Builder(
          builder: (context) => ElevatedButton(
            onPressed: () async {
              result = await Navigator.of(context).push(
                MaterialPageRoute<PrivacyConsentSelection>(
                  builder: (_) => PrivacyConsentScreen(
                    consentRepository: _ConsentRepository(),
                  ),
                ),
              );
            },
            child: const Text('열기'),
          ),
        ),
      ),
    );

    await tester.tap(find.text('열기'));
    await tester.pumpAndSettle();

    final continueButton = tester.widget<FilledButton>(
      find.byKey(const Key('continue-with-consents')),
    );
    expect(continueButton.onPressed, isNull);

    await tester.tap(find.text('[필수 동의] 서비스 이용약관'));
    await tester.pump();
    expect(
      tester
          .widget<FilledButton>(find.byKey(const Key('continue-with-consents')))
          .onPressed,
      isNull,
    );

    await tester.tap(find.text('[필수 확인] 개인정보 처리방침'));
    await tester.pump();
    expect(
      tester
          .widget<FilledButton>(find.byKey(const Key('continue-with-consents')))
          .onPressed,
      isNotNull,
    );

    await tester.tap(find.text('확인하고 계속하기'));
    await tester.pumpAndSettle();

    expect(result?.requiredDocumentIds, ['terms-v1', 'privacy-v1']);
    expect(result?.selectedDocumentIds, {'terms-v1', 'privacy-v1'});
  });

  testWidgets('전체 확인 및 동의는 필수와 선택 문서를 함께 선택', (tester) async {
    await tester.pumpWidget(
      MaterialApp(
        home: PrivacyConsentScreen(consentRepository: _ConsentRepository()),
      ),
    );
    await tester.pumpAndSettle();

    await tester.tap(find.text('전체 확인 및 동의'));
    await tester.pump();

    expect(tester.widget<Checkbox>(find.byType(Checkbox).at(0)).value, isTrue);
    expect(tester.widget<Checkbox>(find.byType(Checkbox).at(1)).value, isTrue);
    expect(tester.widget<Checkbox>(find.byType(Checkbox).at(2)).value, isTrue);
    expect(tester.widget<Checkbox>(find.byType(Checkbox).at(3)).value, isTrue);
  });

  testWidgets('선택 동의 화면은 필수 문서를 숨기고 미선택 상태로 완료', (tester) async {
    PrivacyConsentSelection? result;
    await tester.pumpWidget(
      MaterialApp(
        home: Builder(
          builder: (context) => ElevatedButton(
            onPressed: () async {
              result = await Navigator.of(context).push(
                MaterialPageRoute<PrivacyConsentSelection>(
                  builder: (_) => PrivacyConsentScreen(
                    consentRepository: _ConsentRepository(),
                    mode: PrivacyConsentScreenMode.optional,
                  ),
                ),
              );
            },
            child: const Text('열기'),
          ),
        ),
      ),
    );

    await tester.tap(find.text('열기'));
    await tester.pumpAndSettle();

    expect(find.text('선택 항목 동의'), findsOneWidget);
    expect(find.text('[필수 동의] 서비스 이용약관'), findsNothing);
    expect(find.text('[필수 확인] 개인정보 처리방침'), findsNothing);
    expect(find.text('[선택] 검색·행동 이력 활용'), findsOneWidget);
    expect(
      tester
          .widget<FilledButton>(find.byKey(const Key('continue-with-consents')))
          .onPressed,
      isNotNull,
    );

    await tester.tap(find.text('선택 완료'));
    await tester.pumpAndSettle();

    expect(result?.selectedDocumentIds, isEmpty);
    expect(result?.optionalDocuments, hasLength(1));
  });

  testWidgets('문서 전문 버튼은 현재 문서 URL을 열기', (tester) async {
    Uri? openedUri;
    await tester.pumpWidget(
      MaterialApp(
        home: PrivacyConsentScreen(
          consentRepository: _ConsentRepository(),
          openDocument: (uri) async {
            openedUri = uri;
            return true;
          },
        ),
      ),
    );
    await tester.pumpAndSettle();

    await tester.tap(find.byTooltip('전문 보기').first);
    await tester.pump();

    expect(openedUri, Uri.parse('https://example.com/terms'));
  });

  testWidgets('필수 문서가 없으면 진행 대신 오류를 표시', (tester) async {
    await tester.pumpWidget(
      MaterialApp(
        home: PrivacyConsentScreen(
          consentRepository: _ConsentRepository(documents: const []),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('현재 필수 확인 문서를 불러올 수 없습니다.'), findsOneWidget);
    expect(find.text('다시 시도'), findsOneWidget);
  });
}

class _ConsentRepository implements PrivacyConsentRepository {
  _ConsentRepository({List<ConsentDocument>? documents})
    : documents = documents ?? _documents;

  final List<ConsentDocument> documents;

  static final List<ConsentDocument> _documents = [
    ConsentDocument(
      id: 'terms-v1',
      type: ConsentType.serviceTerms,
      version: 'terms-v1',
      title: '서비스 이용약관',
      required: true,
      effectiveAt: DateTime.utc(2026),
      contentUrl: Uri.parse('https://example.com/terms'),
    ),
    ConsentDocument(
      id: 'privacy-v1',
      type: ConsentType.privacyProcessing,
      version: 'privacy-v1',
      title: '개인정보 처리방침',
      required: true,
      effectiveAt: DateTime.utc(2026),
      contentUrl: Uri.parse('https://example.com/privacy'),
    ),
    ConsentDocument(
      id: 'history-v1',
      type: ConsentType.historyUsage,
      version: 'privacy-v1',
      title: '검색·행동 이력 활용',
      required: false,
      effectiveAt: DateTime.utc(2026),
      contentUrl: Uri.parse('https://example.com/privacy/history'),
    ),
  ];

  @override
  Future<List<ConsentDocument>> getConsentDocuments() async => documents;

  @override
  Future<List<OptionalConsent>> getOptionalConsents() async => const [];

  @override
  Future<OptionalConsent> updateOptionalConsent({
    required String documentId,
    required bool agreed,
    String? presentationLanguage,
  }) {
    throw const AuthException('사용하지 않는 테스트 메서드');
  }
}
