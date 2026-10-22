import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/models/auth_provider.dart';
import 'package:recommend_food_app/models/google_profile_data.dart';
import 'package:recommend_food_app/models/sso_account.dart';
import 'package:recommend_food_app/repositories/provider_sso_authenticator.dart';
import 'package:recommend_food_app/repositories/sso_authenticator.dart';

void main() {
  test('provider에 맞는 인증기로 요청을 전달', () async {
    final google = _FakeAuthenticator(AuthProvider.google);
    final apple = _FakeAuthenticator(AuthProvider.apple);
    final authenticator = ProviderSsoAuthenticator(
      googleAuthenticator: google,
      appleAuthenticator: apple,
    );

    final googleAccount = await authenticator.authenticate(AuthProvider.google);
    final appleAccount = await authenticator.authenticate(AuthProvider.apple);

    expect(googleAccount?.provider, same(AuthProvider.google));
    expect(appleAccount?.provider, same(AuthProvider.apple));
    expect(google.authenticateCount, 1);
    expect(apple.authenticateCount, 1);
  });

  test('Google 프로필과 로그아웃 요청을 각 인증기에 위임', () async {
    final google = _FakeAuthenticator(AuthProvider.google);
    final apple = _FakeAuthenticator(AuthProvider.apple);
    final authenticator = ProviderSsoAuthenticator(
      googleAuthenticator: google,
      appleAuthenticator: apple,
    );

    final profile = await authenticator.requestGoogleProfileData();
    await authenticator.signOut();

    expect(profile.gender, 'F');
    expect(google.profileRequestCount, 1);
    expect(google.signOutCount, 1);
    expect(apple.signOutCount, 1);
  });
}

class _FakeAuthenticator implements SsoAuthenticator {
  _FakeAuthenticator(this.supportedProvider);

  final AuthProvider supportedProvider;
  int authenticateCount = 0;
  int profileRequestCount = 0;
  int signOutCount = 0;

  @override
  Future<SsoAccount?> authenticate(AuthProvider provider) async {
    authenticateCount += 1;
    return SsoAccount(provider: supportedProvider, idToken: 'id-token');
  }

  @override
  Future<GoogleProfileData> requestGoogleProfileData() async {
    profileRequestCount += 1;
    return const GoogleProfileData(gender: 'F');
  }

  @override
  Future<void> signOut() async {
    signOutCount += 1;
  }
}
