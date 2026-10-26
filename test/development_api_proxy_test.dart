import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/config/api_config.dart';
import 'package:recommend_food_app/config/development_api_proxy.dart';

void main() {
  test('미설정과 공백은 직접 연결', () {
    expect(const DevelopmentApiProxy().resolve(), isNull);
    expect(const DevelopmentApiProxy(address: '  ').resolve(), isNull);
  });

  test('개발·프로파일 주소는 직접 연결 우회 없는 프록시 지시문으로 변환', () {
    for (final address in ['127.0.0.1:8888', ' http://127.0.0.1:8888/ ']) {
      expect(
        DevelopmentApiProxy(address: address).resolve(releaseMode: false),
        'PROXY 127.0.0.1:8888',
      );
    }
  });

  test('릴리스는 유효·잘못된 개발 프록시 설정을 모두 무시', () {
    for (final address in ['127.0.0.1:8888', 'invalid', '']) {
      expect(
        DevelopmentApiProxy(address: address).resolve(releaseMode: true),
        isNull,
      );
    }
  });

  test('자격 증명·경로·잘못된 포트·프록시 지시문 삽입 거부', () {
    for (final address in [
      'http://',
      'https://localhost:8888',
      'localhost',
      'localhost:0',
      'localhost:65536',
      'localhost:abc',
      'user:password@localhost:8888',
      'localhost:8888/path',
      'localhost:8888?x=1',
      'localhost:8888#x',
      'localhost:8888; DIRECT',
      'local host:8888',
    ]) {
      expect(
        () => DevelopmentApiProxy(address: address).resolve(),
        throwsA(isA<AppConfigurationException>()),
        reason: address,
      );
    }
  });
}
