import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/config/api_config.dart';
import 'package:recommend_food_app/config/app_env.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  const development = '''
GOOGLE_CLIENT_ID=dev-ios
GOOGLE_SERVER_CLIENT_ID=dev-server
API_BASE_URL=http://localhost:8080
''';
  const production = '''
GOOGLE_CLIENT_ID=prod-ios
GOOGLE_SERVER_CLIENT_ID=prod-server
API_BASE_URL=https://api.example.com
''';

  test('개발 빌드는 기존 .env 사용', () async {
    final bundle = _EnvBundle({'.env': development, '.env.prod': production});
    final env = await AppEnv.load(bundle: bundle);

    expect(bundle.requests, ['.env']);
    expect(env.googleClientId, 'dev-ios');
    expect(env.googleServerClientId, 'dev-server');
    expect(env.apiBaseUrl, 'http://localhost:8080');
  });

  test('운영 빌드는 개발 설정 대신 .env.prod 사용', () async {
    final bundle = _EnvBundle({'.env': development, '.env.prod': production});
    final env = await AppEnv.load(
      useDevelopmentEnvironment: false,
      bundle: bundle,
    );

    expect(bundle.requests, ['.env.prod']);
    expect(env.googleClientId, 'prod-ios');
    expect(env.googleServerClientId, 'prod-server');
    expect(env.apiBaseUrl, 'https://api.example.com');
  });

  test('명시한 파일 경로 우선', () async {
    final bundle = _EnvBundle({'custom.env': production});
    final env = await AppEnv.load(
      path: 'custom.env',
      useDevelopmentEnvironment: false,
      bundle: bundle,
    );

    expect(bundle.requests, ['custom.env']);
    expect(env.googleClientId, 'prod-ios');
  });

  test('운영 파일 누락 시 개발 설정으로 대체하지 않고 실패', () async {
    final bundle = _EnvBundle({'.env': development});

    await expectLater(
      AppEnv.load(useDevelopmentEnvironment: false, bundle: bundle),
      throwsA(isA<AppConfigurationException>()),
    );
    expect(bundle.requests, ['.env.prod']);
  });

  for (final content in [
    '',
    'GOOGLE_CLIENT_ID=prod-ios',
    'GOOGLE_SERVER_CLIENT_ID=prod-server',
    'GOOGLE_CLIENT_ID=""\nGOOGLE_SERVER_CLIENT_ID=prod-server',
    'GOOGLE_CLIENT_ID=prod-ios\nGOOGLE_SERVER_CLIENT_ID=   ',
  ]) {
    test('운영 OAuth 필수 값 누락 거부: $content', () async {
      await expectLater(
        AppEnv.load(
          useDevelopmentEnvironment: false,
          bundle: _EnvBundle({'.env.prod': content}),
        ),
        throwsA(isA<AppConfigurationException>()),
      );
    });
  }

  test('개발 파일 누락은 기존 빈 설정 동작 유지', () async {
    final env = await AppEnv.load(bundle: _EnvBundle({}));

    expect(env.googleClientId, isEmpty);
    expect(env.googleServerClientId, isEmpty);
    expect(env.apiBaseUrl, isEmpty);
  });

  test('주석과 따옴표를 처리하고 URL의 등호 보존', () async {
    final env = await AppEnv.load(
      bundle: _EnvBundle({
        '.env': '''
# ignored=value
// ignored=value
invalid line
=invalid
 GOOGLE_CLIENT_ID = 'ios-id'
GOOGLE_SERVER_CLIENT_ID="server-id"
API_BASE_URL=https://api.example.com/?value=a=b
''',
      }),
    );

    expect(env.googleClientId, 'ios-id');
    expect(env.googleServerClientId, 'server-id');
    expect(env.apiBaseUrl, 'https://api.example.com/?value=a=b');
  });
}

class _EnvBundle extends CachingAssetBundle {
  _EnvBundle(this.contents);

  final Map<String, String> contents;
  final List<String> requests = [];

  @override
  Future<String> loadString(String key, {bool cache = true}) async {
    requests.add(key);
    final content = contents[key];
    if (content == null) {
      throw FlutterError('Missing asset');
    }
    return content;
  }

  @override
  Future<ByteData> load(String key) => throw UnimplementedError();
}
