import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/models/auth_provider.dart';
import 'package:recommend_food_app/models/auth_session.dart';
import 'package:recommend_food_app/models/consent_document.dart';
import 'package:recommend_food_app/models/consent_type.dart';
import 'package:recommend_food_app/models/sign_up_profile.dart';
import 'package:recommend_food_app/models/sso_account.dart';
import 'package:recommend_food_app/models/user_profile.dart';
import 'package:recommend_food_app/repositories/mock_auth_repository.dart';
import 'package:recommend_food_app/repositories/auth_repository.dart';
import 'package:recommend_food_app/services/auth_flow.dart';

import 'helpers/test_food_repository.dart';

void main() {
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

  testWidgets('Apple 인증 취소는 오류 메시지 없이 로그인 화면에 머무름', (tester) async {
    await tester.pumpWidget(
      MaterialApp(
        home: Builder(
          builder: (context) => Scaffold(
            body: FilledButton(
              onPressed: () => AuthFlow(
                authRepository: _CanceledAppleAuthRepository(),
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

    expect(find.byType(SnackBar), findsNothing);
    expect(find.text('Apple 인증 시작'), findsOneWidget);
  });
}

class _CanceledAppleAuthRepository extends MockAuthRepository {
  @override
  Future<AuthSession> signInWithProvider(AuthProvider provider) {
    throw const AuthCanceledException();
  }
}

class _AppleNewMemberAuthRepository extends MockAuthRepository {
  _AppleNewMemberAuthRepository() : super(isRegistered: false);

  SignUpProfile? signUpProfile;
  int googleProfileConsentCount = 0;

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
}
