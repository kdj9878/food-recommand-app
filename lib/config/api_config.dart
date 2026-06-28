import 'dart:io';

/// 백엔드 API 호출에 필요한 공통 설정입니다.
class ApiConfig {
  /// API 설정을 만듭니다.
  const ApiConfig({String? baseUrl}) : _baseUrl = baseUrl;

  static const _configuredBaseUrl = String.fromEnvironment('API_BASE_URL');

  final String? _baseUrl;

  /// 백엔드 API 기본 URL입니다.
  String get baseUrl {
    if (_baseUrl case final value? when value.isNotEmpty) {
      return value;
    }
    if (_configuredBaseUrl.isNotEmpty) {
      return _configuredBaseUrl;
    }
    if (Platform.isAndroid) {
      return 'http://10.0.2.2:8080';
    }
    return 'http://localhost:8080';
  }
}
