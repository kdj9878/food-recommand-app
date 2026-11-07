import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/models/auth_provider.dart';
import 'package:recommend_food_app/repositories/apple_sign_in_authenticator.dart';
import 'package:recommend_food_app/repositories/auth_repository.dart';
import 'package:sign_in_with_apple/sign_in_with_apple.dart';

void main() {
  const rawNonce = 'aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa';

  test('원문 nonce의 SHA-256 값을 Apple에 보내고 서버 요청 값은 원문과 함께 유지', () async {
    String? receivedNonce;
    final authenticator = AppleSignInAuthenticator(
      checkAvailability: () async => true,
      generateRawNonce: () => rawNonce,
      requestCredential: (hashedNonce) async {
        receivedNonce = hashedNonce;
        return const AuthorizationCredentialAppleID(
          userIdentifier: 'apple-user',
          givenName: null,
          familyName: null,
          authorizationCode: 'authorization-code',
          email: null,
          identityToken: 'identity-token',
          state: null,
        );
      },
    );

    final account = await authenticator.authenticate(AuthProvider.apple);

    expect(receivedNonce, 'O6P19DuSYCaDwZruYqIDQrCE3Vlx3dM4CNgaMoh5pUc');
    expect(account?.provider, same(AuthProvider.apple));
    expect(account?.idToken, 'identity-token');
    expect(account?.authorizationCode, 'authorization-code');
    expect(account?.rawNonce, rawNonce);
    expect(account?.email, isNull);
    expect(account?.displayName, isNull);
  });

  test('사용자가 Apple 인증 화면을 취소하면 계정 없이 종료', () async {
    final diagnostics = <String>[];
    final authenticator = AppleSignInAuthenticator(
      checkAvailability: () async => true,
      generateRawNonce: () => rawNonce,
      logDiagnostic: diagnostics.add,
      requestCredential: (_) =>
          throw const SignInWithAppleAuthorizationException(
            code: AuthorizationErrorCode.canceled,
            message: 'canceled',
          ),
    );

    expect(await authenticator.authenticate(AuthProvider.apple), isNull);
    expect(diagnostics, ['authorization_canceled']);
  });

  test('Apple SDK 오류 코드를 사용자 메시지와 민감하지 않은 진단 정보로 변환', () async {
    final diagnostics = <String>[];
    final authenticator = AppleSignInAuthenticator(
      checkAvailability: () async => true,
      generateRawNonce: () => rawNonce,
      logDiagnostic: diagnostics.add,
      requestCredential: (_) =>
          throw const SignInWithAppleAuthorizationException(
            code: AuthorizationErrorCode.invalidResponse,
            message: 'identity-token-value',
          ),
    );

    await expectLater(
      authenticator.authenticate(AuthProvider.apple),
      throwsA(
        isA<AuthException>().having(
          (error) => error.message,
          'message',
          'Apple 로그인 응답을 확인하지 못했습니다. 다시 시도해 주세요.',
        ),
      ),
    );
    expect(diagnostics, ['authorization_failed:invalidResponse']);
    expect(diagnostics.single, isNot(contains('identity-token-value')));
  });

  test('identity token이 없으면 불완전한 Apple 응답을 거부', () async {
    final authenticator = AppleSignInAuthenticator(
      checkAvailability: () async => true,
      generateRawNonce: () => rawNonce,
      requestCredential: (_) async => const AuthorizationCredentialAppleID(
        userIdentifier: 'apple-user',
        givenName: null,
        familyName: null,
        authorizationCode: 'authorization-code',
        email: null,
        identityToken: null,
        state: null,
      ),
    );

    await expectLater(
      authenticator.authenticate(AuthProvider.apple),
      throwsA(
        isA<AuthException>().having(
          (error) => error.message,
          'message',
          'Apple 로그인을 완료하지 못했어요. 잠시 후 다시 시도해 주세요.',
        ),
      ),
    );
  });

  test('Apple 로그인을 지원하지 않는 기기는 SDK 요청 전에 거부', () async {
    var requested = false;
    final authenticator = AppleSignInAuthenticator(
      checkAvailability: () async => false,
      generateRawNonce: () => rawNonce,
      requestCredential: (_) async {
        requested = true;
        throw StateError('호출되면 안 됨');
      },
    );

    await expectLater(
      authenticator.authenticate(AuthProvider.apple),
      throwsA(isA<AuthException>()),
    );
    expect(requested, isFalse);
  });
}
