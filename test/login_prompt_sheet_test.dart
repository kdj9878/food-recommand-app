import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/models/auth_provider.dart';
import 'package:recommend_food_app/models/consent_document.dart';
import 'package:recommend_food_app/models/consent_type.dart';
import 'package:recommend_food_app/models/user_profile.dart';
import 'package:recommend_food_app/repositories/mock_auth_repository.dart';
import 'package:recommend_food_app/widgets/login_prompt_sheet.dart';

void main() {
  testWidgets('iOS에서는 Google과 Apple 로그인 버튼을 함께 표시', (tester) async {
    AuthProvider? selectedProvider;
    await tester.pumpWidget(
      MaterialApp(
        theme: ThemeData(platform: TargetPlatform.iOS),
        home: Scaffold(
          body: LoginPromptSheet(
            consentRepository: _CountingConsentRepository(),
            onProviderPressed: (provider) async {
              selectedProvider = provider;
              return null;
            },
          ),
        ),
      ),
    );

    expect(find.text('Google로 계속하기'), findsOneWidget);
    expect(find.text('Apple로 계속하기'), findsOneWidget);

    for (final provider in ['google', 'apple']) {
      final button = find.byKey(ValueKey('${provider}LoginButton'));
      final label = find.text(
        '${provider == 'google' ? 'Google' : 'Apple'}로 계속하기',
      );
      expect(tester.getSize(button).height, 50);
      expect(tester.getCenter(label).dx, tester.getCenter(button).dx);
      expect(
        tester.widget<TextButton>(button).style!.backgroundColor!.resolve({}),
        Colors.white,
      );
    }

    await tester.tap(find.byKey(const ValueKey('appleLoginButton')));
    expect(selectedProvider, same(AuthProvider.apple));
  });

  testWidgets('Android에서는 Google 로그인만 표시', (tester) async {
    await tester.pumpWidget(
      MaterialApp(
        theme: ThemeData(platform: TargetPlatform.android),
        home: Scaffold(
          body: LoginPromptSheet(
            consentRepository: _CountingConsentRepository(),
            onProviderPressed: (_) async => null,
          ),
        ),
      ),
    );

    expect(find.text('Google로 계속하기'), findsOneWidget);
    expect(find.text('Apple로 계속하기'), findsNothing);
  });

  testWidgets('인증 처리 중 진행 상태를 표시하고 중복 요청을 차단', (tester) async {
    final authentication = Completer<UserProfile?>();
    var requestCount = 0;
    await tester.pumpWidget(
      MaterialApp(
        theme: ThemeData(platform: TargetPlatform.iOS),
        home: Scaffold(
          body: LoginPromptSheet(
            consentRepository: _CountingConsentRepository(),
            onProviderPressed: (_) {
              requestCount += 1;
              return authentication.future;
            },
          ),
        ),
      ),
    );

    await tester.tap(find.byKey(const ValueKey('appleLoginButton')));
    await tester.tap(find.byKey(const ValueKey('appleLoginButton')));
    await tester.pump();

    expect(requestCount, 1);
    expect(
      find.byKey(const ValueKey('loginProgressIndicator')),
      findsOneWidget,
    );
    expect(find.text('Apple 로그인 처리 중입니다.'), findsOneWidget);
    expect(
      tester
          .widget<TextButton>(find.byKey(const ValueKey('guestContinueButton')))
          .onPressed,
      isNull,
    );

    authentication.complete(null);
    await tester.pumpAndSettle();

    expect(find.byKey(const ValueKey('loginProgressIndicator')), findsNothing);
    expect(find.text('Apple로 계속하기'), findsOneWidget);
  });

  testWidgets('인증 성공 후 로그인 모달을 회원 프로필과 함께 닫음', (tester) async {
    UserProfile? result;
    await tester.pumpWidget(
      MaterialApp(
        theme: ThemeData(platform: TargetPlatform.iOS),
        home: Scaffold(
          body: Builder(
            builder: (context) => FilledButton(
              onPressed: () async {
                result = await showModalBottomSheet<UserProfile>(
                  context: context,
                  builder: (_) => LoginPromptSheet(
                    consentRepository: _CountingConsentRepository(),
                    providers: const [AuthProvider.apple],
                    onProviderPressed: (_) async =>
                        const UserProfile.signedIn(),
                  ),
                );
              },
              child: const Text('로그인 열기'),
            ),
          ),
        ),
      ),
    );

    await tester.tap(find.text('로그인 열기'));
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const ValueKey('appleLoginButton')));
    await tester.pumpAndSettle();

    expect(result?.isLoggedIn, isTrue);
    expect(find.text('Apple로 계속하기'), findsNothing);
  });

  testWidgets('게스트로 계속하면 인증 요청 없이 로그인 창을 닫음', (tester) async {
    var requestCount = 0;
    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: Builder(
            builder: (context) => TextButton(
              onPressed: () => showModalBottomSheet<UserProfile>(
                context: context,
                builder: (_) => LoginPromptSheet(
                  consentRepository: _CountingConsentRepository(),
                  onProviderPressed: (_) async {
                    requestCount += 1;
                    return null;
                  },
                ),
              ),
              child: const Text('로그인 열기'),
            ),
          ),
        ),
      ),
    );
    await tester.tap(find.text('로그인 열기'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('게스트로 계속하기'));
    await tester.pumpAndSettle();

    expect(find.byType(LoginPromptSheet), findsNothing);
    expect(requestCount, 0);
  });

  testWidgets('로그인 안내에서 요청할 때만 동의 문서 목록을 표시', (tester) async {
    final repository = _CountingConsentRepository();
    Uri? openedUri;
    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: LoginPromptSheet(
            consentRepository: repository,
            onProviderPressed: (_) async => null,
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
      find.byKey(const ValueKey('loginConsentDocument-mock-privacy-policy-v1')),
    );
    await tester.pump();

    expect(openedUri, Uri.parse('https://example.com/privacy'));
  });

  testWidgets('약관과 개인정보 문서 중 하나라도 없으면 오류를 안내', (tester) async {
    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: LoginPromptSheet(
            consentRepository: _MissingPrivacyDocumentRepository(),
            onProviderPressed: (_) async => null,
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
            onProviderPressed: (_) async => null,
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

  testWidgets('문서 열기 결과가 false이면 오류를 안내하고 목록을 닫을 수 있음', (tester) async {
    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: LoginPromptSheet(
            consentRepository: _CountingConsentRepository(),
            onProviderPressed: (_) async => null,
            openDocument: (_) async => false,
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

    await tester.tap(find.widgetWithText(OutlinedButton, '닫기'));
    await tester.pumpAndSettle();

    expect(find.text('약관 및 개인정보 문서'), findsNothing);
  });

  testWidgets('작은 화면에서 동의 문서 목록을 스크롤해 마지막 문서까지 표시', (tester) async {
    await tester.binding.setSurfaceSize(const Size(390, 600));
    addTearDown(() => tester.binding.setSurfaceSize(null));

    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: LoginPromptSheet(
            consentRepository: _LongConsentRepository(),
            onProviderPressed: (_) async => null,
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
    return super.getConsentDocuments();
  }
}

class _MissingPrivacyDocumentRepository extends MockAuthRepository {
  @override
  Future<List<ConsentDocument>> getConsentDocuments() async => [
    (await super.getConsentDocuments()).firstWhere(
      (document) => document.type == ConsentType.serviceTerms,
    ),
  ];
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
