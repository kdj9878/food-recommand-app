import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/config/api_config.dart';

void main() {
  group('ApiConfig.validateBaseUrl', () {
    test('Release 모드에서는 HTTPS URL을 허용한다', () {
      const url = 'https://api.example.com';

      final result = ApiConfig.validateBaseUrl(url, releaseMode: true);

      expect(result, url);
    });

    test('Release 모드에서는 HTTP URL을 거부한다', () {
      expect(
        () => ApiConfig.validateBaseUrl(
          'http://192.168.0.10:8080',
          releaseMode: true,
        ),
        throwsA(isA<AppConfigurationException>()),
      );
    });

    test('Release 모드에서는 호스트가 없는 HTTPS URL을 거부한다', () {
      expect(
        () => ApiConfig.validateBaseUrl('https:', releaseMode: true),
        throwsA(isA<AppConfigurationException>()),
      );
    });

    test('Debug 모드에서는 로컬 HTTP URL을 허용한다', () {
      const url = 'http://localhost:8080';

      final result = ApiConfig.validateBaseUrl(url, releaseMode: false);

      expect(result, url);
    });
  });
}
