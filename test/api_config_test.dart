import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/config/api_config.dart';

void main() {
  group('ApiConfig.resolveBaseUrl', () {
    test('Release 모드에서는 운영 API 도메인을 사용한다', () {
      const config = ApiConfig(baseUrl: 'http://localhost:8080');

      final result = config.resolveBaseUrl(releaseMode: true);

      expect(result, 'https://api.meochuri.xyz');
    });

    test('Debug 모드에서는 재정의한 URL을 사용한다', () {
      const config = ApiConfig(baseUrl: 'http://192.168.0.10:8080');

      final result = config.resolveBaseUrl(releaseMode: false);

      expect(result, 'http://192.168.0.10:8080');
    });

    test('Android Debug 모드의 기본 URL은 에뮬레이터 호스트를 사용한다', () {
      const config = ApiConfig();

      final result = config.resolveBaseUrl(releaseMode: false, isAndroid: true);

      expect(result, 'http://10.0.2.2:8080');
    });
  });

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
