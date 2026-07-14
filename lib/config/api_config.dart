import 'dart:io';

import 'package:flutter/foundation.dart';

/// 백엔드 API 호출에 필요한 공통 설정입니다.
class ApiConfig {
  /// API 설정을 만듭니다.
  const ApiConfig({String? baseUrl}) : _baseUrl = baseUrl;

  static const _configuredBaseUrl = String.fromEnvironment('API_BASE_URL');

  final String? _baseUrl;

  /// 백엔드 API 기본 URL입니다.
  String get baseUrl {
    if (_baseUrl case final value? when value.isNotEmpty) {
      return validateBaseUrl(value);
    }
    if (_configuredBaseUrl.isNotEmpty) {
      return validateBaseUrl(_configuredBaseUrl);
    }
    if (Platform.isAndroid) {
      return validateBaseUrl('http://10.0.2.2:8080');
    }
    return validateBaseUrl('http://localhost:8080');
  }

  /// Release 빌드에서 API 요청이 HTTPS만 사용하도록 검증합니다.
  @visibleForTesting
  static String validateBaseUrl(
    String value, {
    bool releaseMode = kReleaseMode,
  }) {
    if (!kReleaseMode) {
      return value;
    }

    final uri = Uri.tryParse(value);
    if (uri == null || uri.scheme != 'https' || uri.host.isEmpty) {
      throw StateError('Release builds require an HTTPS API URL.');
    }
    return value;
  }
}
