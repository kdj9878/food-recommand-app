import 'dart:async';

import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/models/auth_provider.dart';
import 'package:recommend_food_app/models/google_profile_data.dart';
import 'package:recommend_food_app/models/sign_up_profile.dart';
import 'package:recommend_food_app/models/sso_account.dart';
import 'package:recommend_food_app/repositories/api_auth_repository.dart';
import 'package:recommend_food_app/repositories/api_client.dart';
import 'package:recommend_food_app/repositories/auth_session_store.dart';
import 'package:recommend_food_app/repositories/auth_token_refresh_service.dart';
import 'package:recommend_food_app/repositories/sso_authenticator.dart';
import 'package:recommend_food_app/services/app_language_controller.dart';
import 'package:shared_preferences_platform_interface/shared_preferences_async_platform_interface.dart';

import 'helpers/language_test_preferences.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();
  final preferences = LanguageTestPreferences();
  setUp(() async {
    SharedPreferencesAsyncPlatform.instance = preferences;
    await AppLanguageController.instance.select('ko');
    await AppLanguageController.instance.initialize();
  });

  test('가입 요청은 현재 UI와 달라도 실제 확인한 전문 언어 사용', () async {
    final client = _Client();
    final repository = ApiAuthRepository(
      authenticator: _Authenticator(),
      deviceId: 'test-device',
      platform: 'ios',
      sessionStore: MemoryAuthSessionStore(),
      apiClient: client,
    );
    await AppLanguageController.instance.select('ja');
    await repository.signUp(
      const SignUpProfile(
        account: SsoAccount(
          provider: AuthProvider.google,
          idToken: 'test-id-token',
        ),
        requiredConsentDocumentIds: ['policy-id'],
        presentationLanguage: 'ko',
      ),
    );
    expect(client.requests.single.languageCode, 'ko');
    expect(client.requests.single.jsonBody!['requiredConsentDocumentIds'], [
      'policy-id',
    ]);
  });

  test('인증 갱신 중 언어를 바꿔도 재동의 저장 재시도는 최초 확인 언어 유지', () async {
    final store = MemoryAuthSessionStore()..saveAccessToken('test-token');
    final client = _Client()..rejectFirst = true;
    final refresh = _Refresh();
    final repository = ApiAuthRepository(
      authenticator: _Authenticator(),
      deviceId: 'test-device',
      platform: 'ios',
      sessionStore: store,
      apiClient: client,
      tokenRefresher: refresh,
    );
    final saving = repository.agreeToRequiredConsents(['policy-id']);
    await refresh.started.future;
    await AppLanguageController.instance.select('ja');
    refresh.release.complete(true);
    await saving;
    expect(client.requests.map((r) => r.languageCode), ['ko', 'ko']);
  });

  test('선택 동의 저장도 확인 언어를 명시하며 미지원 값은 전송 전 거부', () async {
    final client = _Client();
    final repository = ApiAuthRepository(
      authenticator: _Authenticator(),
      deviceId: 'test-device',
      platform: 'ios',
      sessionStore: MemoryAuthSessionStore()..saveAccessToken('test-token'),
      apiClient: client,
    );
    await AppLanguageController.instance.select('ja');
    final result = await repository.updateOptionalConsent(
      documentId: 'policy-id',
      agreed: true,
      presentationLanguage: 'ko',
    );
    expect(client.requests.single.languageCode, 'ko');
    expect(result.agreed, isTrue);
    await expectLater(
      repository.updateOptionalConsent(
        documentId: 'policy-id',
        agreed: true,
        presentationLanguage: 'en',
      ),
      throwsArgumentError,
    );
    expect(client.requests, hasLength(1));
  });
}

class _Client implements ApiClient {
  final requests = <ApiRequest>[];
  bool rejectFirst = false;

  @override
  Future<ApiResponse> send(ApiRequest request) async {
    requests.add(request);
    if (rejectFirst && requests.length == 1) {
      return const ApiResponse(statusCode: 401, body: '{}');
    }
    if (request.uri.path.contains('optional-consents')) {
      return const ApiResponse(
        statusCode: 200,
        body: '''
      {"documentId":"policy-id","type":"GOOGLE_PROFILE","version":"v1","title":"동의",
       "contentUrl":"https://example.test/ko/v1","effectiveAt":"2026-12-13T00:00:00Z","agreed":true,"decidedAt":null}
    ''',
      );
    }
    if (request.uri.path.endsWith('required-consents')) {
      return const ApiResponse(statusCode: 204, body: '');
    }
    return const ApiResponse(
      statusCode: 200,
      body: '{"accessToken":"test-access","refreshToken":"test-refresh"}',
    );
  }
}

class _Refresh implements AuthTokenRefresher {
  final started = Completer<void>();
  final release = Completer<bool>();
  @override
  Future<bool> refresh() {
    started.complete();
    return release.future;
  }

  @override
  Future<void> invalidate() async {}
}

class _Authenticator implements SsoAuthenticator {
  @override
  Future<SsoAccount?> authenticate(AuthProvider provider) async => null;
  @override
  Future<GoogleProfileData> requestGoogleProfileData() async =>
      throw UnimplementedError();
  @override
  Future<void> signOut() async {}
}
