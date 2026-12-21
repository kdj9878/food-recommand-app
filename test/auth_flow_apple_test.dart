import 'dart:async';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/models/auth_provider.dart';
import 'package:recommend_food_app/models/auth_session.dart';
import 'package:recommend_food_app/models/consent_document.dart';
import 'package:recommend_food_app/models/consent_type.dart';
import 'package:recommend_food_app/models/optional_consent.dart';
import 'package:recommend_food_app/models/sign_up_profile.dart';
import 'package:recommend_food_app/models/sso_account.dart';
import 'package:recommend_food_app/models/user_profile.dart';
import 'package:recommend_food_app/repositories/mock_auth_repository.dart';
import 'package:recommend_food_app/repositories/auth_repository.dart';
import 'package:recommend_food_app/services/auth_flow.dart';
import 'package:recommend_food_app/services/personal_data_processing_consent_service.dart';
import 'package:recommend_food_app/widgets/login_prompt_sheet.dart';

import 'helpers/test_food_repository.dart';

void main() {
  for (final fails in [false, true]) {
    testWidgets('이전 계정의 프로필 완료(오류=$fails)는 새 계정의 동의를 되돌리지 않음', (tester) async {
      final gate = Completer<UserProfile>();
      final repository = _FailingGoogleProfileAuthRepository(profileGate: gate);
      final processing = PersonalDataProcessingConsentService.instance;
      await processing.reset();
      addTearDown(processing.reset);
      UserProfile? result;
      await tester.pumpWidget(
        MaterialApp(
          home: Builder(
            builder: (context) => TextButton(
              onPressed: () async {
                result = await AuthFlow(
                  authRepository: repository,
                  foodRepository: const TestFoodRepository(),
                ).signInWithProvider(context, AuthProvider.google);
              },
              child: const Text('start'),
            ),
          ),
        ),
      );
      await tester.tap(find.text('start'));
      await tester.pumpAndSettle();
      for (final label in [
        '[필수 동의] 서비스 이용약관',
        '[필수 확인] 개인정보 처리방침',
        '[선택] Google 프로필 활용',
      ]) {
        await tester.tap(find.text(label));
        await tester.pump();
      }
      await tester.tap(find.text('확인하고 계속하기'));
      await tester.pumpAndSettle();
      expect(repository.googleProfileDecisions, [true]);
      await processing.reset();
      if (fails) {
        gate.completeError(const AuthException('old account profile failed'));
      } else {
        gate.complete(const UserProfile.signedIn());
      }
      await tester.pumpAndSettle();
      expect(repository.googleProfileDecisions, [true]);
      expect(result, isNull);
      expect(processing.crashDiagnosticsAllowed, isFalse);
      expect(find.byType(AlertDialog), findsNothing);
    });
  }
  testWidgets('Apple 신규 가입에서는 Google 프로필 동의를 제외', (tester) async {
    final repository = _AppleNewMemberAuthRepository();
    await tester.pumpWidget(
      MaterialApp(
        home: Builder(
          builder: (context) => Scaffold(
            body: FilledButton(
              onPressed: () => AuthFlow(
                authRepository: repository,
                foodRepository: const TestFoodRepository(),
              ).signInWithProvider(context, AuthProvider.apple),
              child: const Text('Apple 인증 시작'),
            ),
          ),
        ),
      ),
    );

    await tester.tap(find.text('Apple 인증 시작'));
    await tester.pumpAndSettle();

    expect(find.text('[선택] Google 프로필 활용'), findsNothing);
    expect(find.text('[필수 동의] 서비스 이용약관'), findsOneWidget);
    expect(find.text('[필수 확인] 개인정보 처리방침'), findsOneWidget);

    await tester.tap(find.text('[필수 동의] 서비스 이용약관'));
    await tester.pump();
    await tester.tap(find.text('[필수 확인] 개인정보 처리방침'));
    await tester.pump();
    await tester.tap(find.text('확인하고 계속하기'));
    await tester.pumpAndSettle();

    expect(
      repository.signUpProfile?.account.provider,
      same(AuthProvider.apple),
    );
    expect(repository.googleProfileConsentCount, 0);
  });

  testWidgets('Apple 미가입 응답은 로그인 모달을 닫고 가입 동의 화면으로 이동', (tester) async {
    final repository = _AppleNewMemberAuthRepository();
    await tester.pumpWidget(
      MaterialApp(
        theme: ThemeData(platform: TargetPlatform.iOS),
        home: Builder(
          builder: (pageContext) => Scaffold(
            body: FilledButton(
              onPressed: () => showModalBottomSheet<void>(
                context: pageContext,
                builder: (sheetContext) => LoginPromptSheet(
                  consentRepository: repository,
                  providers: const [AuthProvider.apple],
                  onProviderPressed: (provider) =>
                      AuthFlow(
                        authRepository: repository,
                        foodRepository: const TestFoodRepository(),
                      ).signInWithProvider(
                        pageContext,
                        provider,
                        onRegistrationRequired: () async {
                          if (sheetContext.mounted) {
                            final sheetRoute = ModalRoute.of(sheetContext);
                            Navigator.of(sheetContext).pop();
                            await sheetRoute?.completed;
                          }
                        },
                      ),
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
    await tester.tap(find.byKey(const ValueKey('appleLoginButton')));
    await tester.pumpAndSettle();

    expect(find.text('로그인이 필요합니다'), findsNothing);
    expect(find.text('[필수 동의] 서비스 이용약관'), findsOneWidget);
    expect(find.text('[필수 확인] 개인정보 처리방침'), findsOneWidget);
  });

  testWidgets('Apple 인증 취소는 오류 메시지 없이 로그인 화면에 머무름', (tester) async {
    final diagnosticEvents = <String>[];
    await tester.pumpWidget(
      MaterialApp(
        home: Builder(
          builder: (context) => Scaffold(
            body: FilledButton(
              onPressed: () => AuthFlow(
                authRepository: _CanceledAppleAuthRepository(),
                foodRepository: const TestFoodRepository(),
                logDiagnostic: (event, error, stackTrace) {
                  diagnosticEvents.add(event);
                },
              ).signInWithProvider(context, AuthProvider.apple),
              child: const Text('Apple 인증 시작'),
            ),
          ),
        ),
      ),
    );

    await tester.tap(find.text('Apple 인증 시작'));
    await tester.pumpAndSettle();

    expect(find.byType(SnackBar), findsNothing);
    expect(find.text('Apple 인증 시작'), findsOneWidget);
    expect(diagnosticEvents, isEmpty);
  });

  testWidgets('Apple 신규 가입 동의 화면에서 이탈하면 SSO 상태를 정리', (tester) async {
    final repository = _AppleNewMemberAuthRepository();
    await tester.pumpWidget(
      MaterialApp(
        home: Builder(
          builder: (context) => Scaffold(
            body: FilledButton(
              onPressed: () => AuthFlow(
                authRepository: repository,
                foodRepository: const TestFoodRepository(),
              ).signInWithProvider(context, AuthProvider.apple),
              child: const Text('Apple 인증 시작'),
            ),
          ),
        ),
      ),
    );

    await tester.tap(find.text('Apple 인증 시작'));
    await tester.pumpAndSettle();
    await tester.pageBack();
    await tester.pumpAndSettle();

    expect(repository.signOutCount, 1);
    expect(repository.signUpProfile, isNull);
    expect(find.text('Apple 인증 시작'), findsOneWidget);
  });

  testWidgets('기존 Apple 회원 동의 조회 실패 시 세션을 정리하고 오류를 안내', (tester) async {
    final repository = _FailingConsentAppleAuthRepository();
    await tester.pumpWidget(
      MaterialApp(
        home: Builder(
          builder: (context) => Scaffold(
            body: FilledButton(
              onPressed: () => AuthFlow(
                authRepository: repository,
                foodRepository: const TestFoodRepository(),
              ).signInWithProvider(context, AuthProvider.apple),
              child: const Text('Apple 인증 시작'),
            ),
          ),
        ),
      ),
    );

    await tester.tap(find.text('Apple 인증 시작'));
    await tester.pumpAndSettle();

    expect(repository.signOutCount, 1);
    expect(find.text('선택 동의 정보를 확인하지 못했습니다.'), findsOneWidget);
  });

  testWidgets('Google 프로필 적용 실패 시 선택 동의를 철회하고 가입을 완료', (tester) async {
    final repository = _FailingGoogleProfileAuthRepository();
    UserProfile? result;
    await tester.pumpWidget(
      MaterialApp(
        home: Builder(
          builder: (context) => Scaffold(
            body: FilledButton(
              onPressed: () async {
                result = await AuthFlow(
                  authRepository: repository,
                  foodRepository: const TestFoodRepository(),
                ).signInWithProvider(context, AuthProvider.google);
              },
              child: const Text('Google 인증 시작'),
            ),
          ),
        ),
      ),
    );

    await tester.tap(find.text('Google 인증 시작'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('[필수 동의] 서비스 이용약관'));
    await tester.pump();
    await tester.tap(find.text('[필수 확인] 개인정보 처리방침'));
    await tester.pump();
    await tester.tap(find.text('[선택] Google 프로필 활용'));
    await tester.pump();
    await tester.tap(find.text('확인하고 계속하기'));
    await tester.pumpAndSettle();

    expect(repository.googleProfileDecisions, [true, false]);
    expect(result?.isLoggedIn, isTrue);
    expect(find.text('선택 동의 상태를 저장하지 못했습니다. 설정에서 다시 시도해 주세요.'), findsOneWidget);
  });

  testWidgets('Apple 로그인 서버 오류 후 모달에서 다시 시도 가능', (tester) async {
    final repository = _FailingAppleAuthRepository();
    final diagnosticEvents = <String>[];
    await tester.pumpWidget(
      MaterialApp(
        theme: ThemeData(platform: TargetPlatform.iOS),
        home: Scaffold(
          body: LoginPromptSheet(
            consentRepository: repository,
            providers: const [AuthProvider.apple],
            onProviderPressed: (provider) =>
                AuthFlow(
                  authRepository: repository,
                  foodRepository: const TestFoodRepository(),
                  logDiagnostic: (event, error, stackTrace) {
                    diagnosticEvents.add('$event:$error');
                  },
                ).signInWithProvider(
                  tester.element(find.byType(LoginPromptSheet)),
                  provider,
                ),
          ),
        ),
      ),
    );

    await tester.tap(find.byKey(const ValueKey('appleLoginButton')));
    await tester.pumpAndSettle();

    expect(find.text('요청을 완료하지 못했어요. 잠시 후 다시 시도해 주세요.'), findsOneWidget);
    expect(find.text('Apple로 계속하기'), findsOneWidget);
    expect(repository.signInCount, 1);
    expect(diagnosticEvents, [
      'authentication_failed:apple:요청을 완료하지 못했어요. 잠시 후 다시 시도해 주세요.',
    ]);

    expect(find.byType(AlertDialog), findsOneWidget);
    await tester.tap(find.text('확인'));
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const ValueKey('appleLoginButton')));
    await tester.pumpAndSettle();

    expect(repository.signInCount, 2);
    expect(find.text('Apple로 계속하기'), findsOneWidget);
    expect(diagnosticEvents, hasLength(2));
  });

  testWidgets('실제 로그인 모달 위에 서버 실패 안내를 표시하고 확인 후 재시도', (tester) async {
    final repository = _FailingAppleAuthRepository();
    await tester.pumpWidget(
      MaterialApp(
        home: Builder(
          builder: (pageContext) => Scaffold(
            body: TextButton(
              onPressed: () => showModalBottomSheet<void>(
                context: pageContext,
                builder: (_) => LoginPromptSheet(
                  providers: const [AuthProvider.apple],
                  consentRepository: repository,
                  onProviderPressed: (provider) => AuthFlow(
                    authRepository: repository,
                    foodRepository: const TestFoodRepository(),
                  ).signInWithProvider(pageContext, provider),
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
    await tester.tap(find.byKey(const ValueKey('appleLoginButton')));
    await tester.pumpAndSettle();
    expect(find.byType(AlertDialog), findsOneWidget);
    expect(
      find.text('요청을 완료하지 못했어요. 잠시 후 다시 시도해 주세요.').hitTestable(),
      findsOneWidget,
    );
    await tester.tap(find.text('확인'));
    await tester.pumpAndSettle();
    expect(find.byType(AlertDialog), findsNothing);
    expect(
      find.byKey(const ValueKey('appleLoginButton')).hitTestable(),
      findsOneWidget,
    );
    await tester.tap(find.byKey(const ValueKey('appleLoginButton')));
    await tester.pumpAndSettle();
    expect(repository.signInCount, 2);
    expect(find.byType(AlertDialog), findsOneWidget);
  });
}

class _CanceledAppleAuthRepository extends MockAuthRepository {
  @override
  Future<AuthSession> signInWithProvider(AuthProvider provider) {
    throw const AuthCanceledException();
  }
}

class _FailingAppleAuthRepository extends MockAuthRepository {
  int signInCount = 0;

  @override
  Future<AuthSession> signInWithProvider(AuthProvider provider) {
    signInCount += 1;
    throw const AuthException('요청을 완료하지 못했어요. 잠시 후 다시 시도해 주세요.');
  }
}

class _FailingConsentAppleAuthRepository extends MockAuthRepository {
  _FailingConsentAppleAuthRepository() : super(isRegistered: true);

  int signOutCount = 0;

  @override
  Future<List<OptionalConsent>> getOptionalConsents() {
    throw const AuthException('선택 동의 정보를 확인하지 못했습니다.');
  }

  @override
  Future<void> signOut() async {
    signOutCount += 1;
  }
}

class _FailingGoogleProfileAuthRepository extends MockAuthRepository {
  _FailingGoogleProfileAuthRepository({this.profileGate})
    : super(isRegistered: false);

  final Completer<UserProfile>? profileGate;

  final List<bool> googleProfileDecisions = [];

  ConsentDocument get _googleProfileDocument => ConsentDocument(
    id: 'google-profile',
    type: ConsentType.googleProfile,
    version: '1',
    title: 'Google 프로필 활용',
    required: false,
    effectiveAt: DateTime.utc(2026),
    contentUrl: Uri.parse('https://example.com/google-profile'),
  );

  @override
  Future<List<ConsentDocument>> getConsentDocuments() async => [
    ConsentDocument(
      id: 'terms',
      type: ConsentType.serviceTerms,
      version: '1',
      title: '서비스 이용약관',
      required: true,
      effectiveAt: DateTime.utc(2026),
      contentUrl: Uri.parse('https://example.com/terms'),
    ),
    ConsentDocument(
      id: 'privacy',
      type: ConsentType.privacyProcessing,
      version: '1',
      title: '개인정보 처리방침',
      required: true,
      effectiveAt: DateTime.utc(2026),
      contentUrl: Uri.parse('https://example.com/privacy'),
    ),
    _googleProfileDocument,
  ];

  @override
  Future<OptionalConsent> updateOptionalConsent({
    required String documentId,
    required bool agreed,
  }) async {
    googleProfileDecisions.add(agreed);
    final document = _googleProfileDocument;
    return OptionalConsent(
      documentId: document.id,
      type: document.type,
      version: document.version,
      title: document.title,
      contentUrl: document.contentUrl,
      effectiveAt: document.effectiveAt,
      agreed: agreed,
      decidedAt: DateTime.utc(2026, 1, 1),
    );
  }

  @override
  Future<UserProfile> applyGoogleProfileConsent({
    required UserProfile currentProfile,
    required bool agreed,
  }) {
    if (profileGate != null) return profileGate!.future;
    throw const AuthException('Google 프로필을 적용하지 못했습니다.');
  }
}

class _AppleNewMemberAuthRepository extends MockAuthRepository {
  _AppleNewMemberAuthRepository() : super(isRegistered: false);

  SignUpProfile? signUpProfile;
  int googleProfileConsentCount = 0;
  int signOutCount = 0;

  @override
  Future<AuthSession> signInWithProvider(AuthProvider provider) async {
    return const AuthSession(
      account: SsoAccount(
        provider: AuthProvider.apple,
        idToken: 'apple-id-token',
        authorizationCode: 'authorization-code',
        rawNonce: 'aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa',
      ),
      isRegistered: false,
    );
  }

  @override
  Future<List<ConsentDocument>> getConsentDocuments() async => [
    ConsentDocument(
      id: 'terms',
      type: ConsentType.serviceTerms,
      version: '1',
      title: '서비스 이용약관',
      required: true,
      effectiveAt: DateTime.utc(2026),
      contentUrl: Uri.parse('https://example.com/terms'),
    ),
    ConsentDocument(
      id: 'privacy',
      type: ConsentType.privacyProcessing,
      version: '1',
      title: '개인정보 처리방침',
      required: true,
      effectiveAt: DateTime.utc(2026),
      contentUrl: Uri.parse('https://example.com/privacy'),
    ),
    ConsentDocument(
      id: 'google-profile',
      type: ConsentType.googleProfile,
      version: '1',
      title: 'Google 프로필 활용',
      required: false,
      effectiveAt: DateTime.utc(2026),
      contentUrl: Uri.parse('https://example.com/google-profile'),
    ),
  ];

  @override
  Future<UserProfile> signUp(SignUpProfile profile) async {
    signUpProfile = profile;
    return const UserProfile.signedIn();
  }

  @override
  Future<UserProfile> applyGoogleProfileConsent({
    required UserProfile currentProfile,
    required bool agreed,
  }) async {
    googleProfileConsentCount += 1;
    return currentProfile;
  }

  @override
  Future<void> signOut() async {
    signOutCount += 1;
  }
}
