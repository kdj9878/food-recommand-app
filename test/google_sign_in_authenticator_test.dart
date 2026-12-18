import 'package:flutter/foundation.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:google_sign_in/google_sign_in.dart';
import 'package:recommend_food_app/models/auth_provider.dart';
import 'package:recommend_food_app/repositories/auth_repository.dart';
import 'package:recommend_food_app/repositories/google_sign_in_authenticator.dart';

void main() {
  for (final platform in [TargetPlatform.android, TargetPlatform.iOS]) {
    test('Google 초기화의 플랫폼별 OAuth client 사용: $platform', () async {
      debugDefaultTargetPlatformOverride = platform;
      addTearDown(() => debugDefaultTargetPlatformOverride = null);
      final sdk = _FailingGoogleSignIn(
        code: GoogleSignInExceptionCode.canceled,
      );
      final authenticator = GoogleSignInAuthenticator(
        googleSignIn: sdk,
        clientId: 'ios-client',
        serverClientId: 'web-server-client',
      );

      expect(await authenticator.authenticate(AuthProvider.google), isNull);
      expect(
        sdk.initializedClientId,
        platform == TargetPlatform.iOS ? 'ios-client' : isNull,
      );
      expect(sdk.initializedServerClientId, 'web-server-client');
    });
  }

  for (final failInitialization in [false, true]) {
    test('Google ${failInitialization ? '초기화' : '로그인'} 오류 상세 원문 미노출', () async {
      final authenticator = GoogleSignInAuthenticator(
        googleSignIn: _FailingGoogleSignIn(
          failInitialization: failInitialization,
          code: GoogleSignInExceptionCode.unknownError,
        ),
      );
      await expectLater(
        authenticator.authenticate(AuthProvider.google),
        throwsA(
          isA<AuthException>().having(
            (error) => error.message,
            'message',
            'Google 로그인을 완료하지 못했어요. 잠시 후 다시 시도해 주세요.',
          ),
        ),
      );
    });
  }

  test('Google 로그인 취소 시 오류 안내 없이 종료', () async {
    final authenticator = GoogleSignInAuthenticator(
      googleSignIn: _FailingGoogleSignIn(
        code: GoogleSignInExceptionCode.canceled,
      ),
    );
    expect(await authenticator.authenticate(AuthProvider.google), isNull);
  });

  test('Google 로그인 미지원 기기에는 기기 기준 안내 표시', () async {
    final authenticator = GoogleSignInAuthenticator(
      googleSignIn: _FailingGoogleSignIn(
        code: GoogleSignInExceptionCode.unknownError,
        supported: false,
      ),
    );
    await expectLater(
      authenticator.authenticate(AuthProvider.google),
      throwsA(
        isA<AuthException>().having(
          (error) => error.message,
          'message',
          '이 기기에서는 Google 로그인을 사용할 수 없어요.',
        ),
      ),
    );
  });
}

class _FailingGoogleSignIn implements GoogleSignIn {
  _FailingGoogleSignIn({
    required this.code,
    this.failInitialization = false,
    this.supported = true,
  });

  final GoogleSignInExceptionCode code;
  final bool failInitialization;
  final bool supported;
  String? initializedClientId;
  String? initializedServerClientId;

  @override
  Future<void> initialize({
    String? clientId,
    String? serverClientId,
    String? nonce,
    String? hostedDomain,
  }) async {
    initializedClientId = clientId;
    initializedServerClientId = serverClientId;
    if (failInitialization) throw _error;
  }

  GoogleSignInException get _error => GoogleSignInException(
    code: code,
    description: 'internal-sensitive-reason',
  );

  @override
  bool supportsAuthenticate() => supported;

  @override
  Future<GoogleSignInAccount> authenticate({
    List<String> scopeHint = const [],
  }) async {
    throw _error;
  }

  @override
  dynamic noSuchMethod(Invocation invocation) => super.noSuchMethod(invocation);
}
