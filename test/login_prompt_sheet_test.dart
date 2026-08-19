import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/models/consent_document.dart';
import 'package:recommend_food_app/models/consent_type.dart';
import 'package:recommend_food_app/repositories/mock_auth_repository.dart';
import 'package:recommend_food_app/widgets/login_prompt_sheet.dart';

void main() {
  testWidgets('로그인 안내에서 요청할 때만 동의 문서 목록을 표시', (tester) async {
    final repository = _CountingConsentRepository();
    Uri? openedUri;
    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: LoginPromptSheet(
            consentRepository: repository,
            onProviderPressed: (_) {},
            openDocument: (uri) async {
              openedUri = uri;
              return true;
            },
          ),
        ),
      ),
    );

    expect(repository.loadCount, 0);
    expect(find.text('서비스 이용약관'), findsNothing);
    expect(
      find.textContaining('메추리 이용약관에 동의하고 개인정보 처리방침을 확인한 것으로 봅니다.'),
      findsOneWidget,
    );

    await tester.tap(find.byKey(const ValueKey('loginConsentDocumentsButton')));
    await tester.pumpAndSettle();

    expect(repository.loadCount, 1);
    expect(find.text('약관 및 개인정보 문서'), findsOneWidget);
    expect(find.text('서비스 이용약관'), findsOneWidget);
    expect(find.text('개인정보 처리방침'), findsOneWidget);
    expect(find.text('검색·행동 이력 활용'), findsNothing);
    expect(
      tester
          .getSize(find.byKey(const ValueKey('loginConsentDocumentsSheet')))
          .height,
      lessThan(
        tester.view.physicalSize.height / tester.view.devicePixelRatio * 0.8,
      ),
    );

    await tester.tap(
      find.byKey(const ValueKey('loginConsentDocument-mock-service-terms-v1')),
    );
    await tester.pump();

    expect(openedUri, Uri.parse('https://example.com/terms'));

    await tester.tap(
      find.byKey(const ValueKey('loginConsentDocument-privacy-v1')),
    );
    await tester.pump();

    expect(openedUri, Uri.parse('https://example.com/privacy'));
  });

  testWidgets('약관과 개인정보 문서 중 하나라도 없으면 오류를 안내', (tester) async {
    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: LoginPromptSheet(
            consentRepository: const MockAuthRepository(),
            onProviderPressed: (_) {},
          ),
        ),
      ),
    );

    await tester.tap(find.byKey(const ValueKey('loginConsentDocumentsButton')));
    await tester.pumpAndSettle();

    expect(find.text('동의 문서를 불러오지 못했습니다.'), findsOneWidget);
    expect(
      find.byKey(const ValueKey('loginConsentDocumentsSheet')),
      findsNothing,
    );
  });

  testWidgets('문서 URL 실행 채널이 실패하면 오류를 안내', (tester) async {
    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: LoginPromptSheet(
            consentRepository: _CountingConsentRepository(),
            onProviderPressed: (_) {},
            openDocument: (_) => throw PlatformException(code: 'unavailable'),
          ),
        ),
      ),
    );

    await tester.tap(find.byKey(const ValueKey('loginConsentDocumentsButton')));
    await tester.pumpAndSettle();
    await tester.tap(
      find.byKey(const ValueKey('loginConsentDocument-mock-service-terms-v1')),
    );
    await tester.pump();

    expect(find.text('문서 전문을 열 수 없습니다.'), findsOneWidget);
  });

  testWidgets('작은 화면에서 동의 문서 목록을 스크롤해 마지막 문서까지 표시', (tester) async {
    await tester.binding.setSurfaceSize(const Size(390, 600));
    addTearDown(() => tester.binding.setSurfaceSize(null));

    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: LoginPromptSheet(
            consentRepository: _LongConsentRepository(),
            onProviderPressed: (_) {},
            openDocument: (_) async => true,
          ),
        ),
      ),
    );

    await tester.tap(find.byKey(const ValueKey('loginConsentDocumentsButton')));
    await tester.pumpAndSettle();

    expect(tester.takeException(), isNull);
    await tester.scrollUntilVisible(
      find.text('동의 문서 8'),
      200,
      scrollable: find.descendant(
        of: find.byKey(const ValueKey('loginConsentDocumentList')),
        matching: find.byType(Scrollable),
      ),
    );

    expect(find.text('동의 문서 8'), findsOneWidget);
    expect(tester.takeException(), isNull);
  });
}

class _CountingConsentRepository extends MockAuthRepository {
  _CountingConsentRepository();

  int loadCount = 0;

  @override
  Future<List<ConsentDocument>> getConsentDocuments() async {
    loadCount += 1;
    return [
      ...await super.getConsentDocuments(),
      ConsentDocument(
        id: 'privacy-v1',
        type: ConsentType.privacyProcessing,
        version: 'privacy-v1',
        title: '개인정보 처리방침',
        required: true,
        effectiveAt: DateTime.utc(2026),
        contentUrl: Uri.parse('https://example.com/privacy'),
      ),
    ];
  }
}

class _LongConsentRepository extends MockAuthRepository {
  @override
  Future<List<ConsentDocument>> getConsentDocuments() async {
    return List.generate(
      8,
      (index) => ConsentDocument(
        id: 'document-${index + 1}',
        type: index == 0
            ? ConsentType.privacyProcessing
            : ConsentType.serviceTerms,
        version: 'v${index + 1}',
        title: '동의 문서 ${index + 1}',
        required: true,
        effectiveAt: DateTime.utc(2026, 8, index + 1),
        contentUrl: Uri.parse('https://example.com/document-${index + 1}'),
      ),
    );
  }
}
