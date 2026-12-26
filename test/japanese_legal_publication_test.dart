import 'dart:convert';
import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/config/api_config.dart';
import 'package:recommend_food_app/models/auth_provider.dart';
import 'package:recommend_food_app/models/google_profile_data.dart';
import 'package:recommend_food_app/models/sso_account.dart';
import 'package:recommend_food_app/repositories/api_auth_repository.dart';
import 'package:recommend_food_app/repositories/api_client.dart';
import 'package:recommend_food_app/repositories/auth_session_store.dart';
import 'package:recommend_food_app/repositories/sso_authenticator.dart';
import 'package:recommend_food_app/services/app_language_controller.dart';
import 'package:shared_preferences_platform_interface/shared_preferences_async_platform_interface.dart';

import 'helpers/language_test_preferences.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  test('일본어 문서 6종의 게시 URL을 수신하고 한국어 전환 시 정책 ID 유지', () async {
    HttpOverrides.global = null;
    SharedPreferencesAsyncPlatform.instance = LanguageTestPreferences();
    await AppLanguageController.instance.initialize();
    await AppLanguageController.instance.select('ja');
    addTearDown(() => AppLanguageController.instance.select('ko'));
    final manifest =
        jsonDecode(
              File('legal-site/public/legal/manifest.json').readAsStringSync(),
            )
            as Map<String, dynamic>;
    final registry =
        jsonDecode(
              File('legal-site/japanese-translations.json').readAsStringSync(),
            )
            as Map<String, dynamic>;
    final translations = (manifest['documents'] as List)
        .cast<Map<String, dynamic>>()
        .where((document) => document['locale'] == 'ja')
        .toList();
    expect(translations, hasLength(6));
    final titles = {
      for (final document in registry['documents'] as List)
        document['source'] as String: document['title'] as String,
    };
    final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    addTearDown(() => server.close(force: true));
    final languages = <String?>[];
    server.listen((request) async {
      final language = request.headers.value(HttpHeaders.acceptLanguageHeader);
      languages.add(language);
      request.response.headers.contentType = ContentType.json;
      request.response.headers.set(
        HttpHeaders.contentLanguageHeader,
        language!,
      );
      request.response.write(
        jsonEncode([
          for (var i = 0; i < translations.length; i++)
            {
              'id': 'policy-$i',
              'type': translations[i]['type'] == 'PRIVACY_POLICY'
                  ? 'PRIVACY_PROCESSING'
                  : translations[i]['type'],
              'version': translations[i]['version'],
              'title': titles[translations[i]['source']],
              'required': i < 2,
              'effectiveAt': translations[i]['effectiveAt'],
              'contentUrl': (translations[i]['versionUrl'] as String)
                  .replaceFirst(
                    '/legal/ja/',
                    language == 'ja' ? '/legal/ja/' : '/legal/',
                  ),
            },
        ]),
      );
      await request.response.close();
    });
    final repository = ApiAuthRepository(
      authenticator: _UnusedAuthenticator(),
      deviceId: 'test-device',
      platform: 'ios',
      apiConfig: ApiConfig(baseUrl: 'http://127.0.0.1:${server.port}'),
      sessionStore: MemoryAuthSessionStore(),
      apiClient: const IoApiClient(),
    );
    final japanese = await repository.getConsentDocuments();
    for (var i = 0; i < japanese.length; i++) {
      expect(japanese[i].contentUrl.toString(), translations[i]['versionUrl']);
      expect(japanese[i].title, titles[translations[i]['source']]);
      final relative = japanese[i].contentUrl.path.replaceFirst('/legal/', '');
      final page = File(
        'legal-site/public/legal/$relative/index.html',
      ).readAsStringSync();
      expect(page, contains('<html lang="ja">'));
      expect(page, isNot(contains('草案')));
      expect(page, contains('/legal/ja/support'));
    }
    await AppLanguageController.instance.select('ko');
    final korean = await repository.getConsentDocuments();
    expect(languages, ['ja', 'ko']);
    expect(korean.map((d) => d.id), japanese.map((d) => d.id));
    expect(korean.map((d) => d.version), japanese.map((d) => d.version));
    expect(korean.every((d) => !d.contentUrl.path.contains('/ja/')), isTrue);
  });
}

class _UnusedAuthenticator implements SsoAuthenticator {
  @override
  Future<SsoAccount?> authenticate(AuthProvider provider) =>
      throw UnimplementedError();

  @override
  Future<GoogleProfileData> requestGoogleProfileData() =>
      throw UnimplementedError();

  @override
  Future<void> signOut() async {}
}
