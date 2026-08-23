import 'dart:io';

import 'package:flutter/foundation.dart';

/// 앱을 다시 실행해도 해결되지 않는 API 환경 설정 오류.
class AppConfigurationException implements Exception {
  /// [message]를 포함하는 배포 설정 오류 생성
  const AppConfigurationException(this.message);

  /// 환경 설정 검증 실패 사유
  final String message;

  @override
  String toString() => message;
}

/// 백엔드 API 호출에 필요한 공통 설정.
class ApiConfig {
  /// 선택적인 [baseUrl] 재정의 값을 사용하는 API 설정 생성
  const ApiConfig({String? baseUrl}) : _baseUrl = baseUrl;

  static const _configuredBaseUrl = String.fromEnvironment('API_BASE_URL');
  static const _productionBaseUrl = 'https://api.meochuri.xyz';

  final String? _baseUrl;

  /// 앱 시작 시 API 환경 설정을 검증.
  void validate() {
    final _ = baseUrl;
  }

  /// 백엔드 API 기본 URL.
  String get baseUrl => resolveBaseUrl();

  /// 빌드 모드와 플랫폼에 맞는 백엔드 API 기본 URL.
  @visibleForTesting
  String resolveBaseUrl({bool releaseMode = kReleaseMode, bool? isAndroid}) {
    if (releaseMode) {
      return validateBaseUrl(_productionBaseUrl, releaseMode: true);
    }
    if (_baseUrl case final value? when value.isNotEmpty) {
      return validateBaseUrl(value, releaseMode: false);
    }
    if (_configuredBaseUrl.isNotEmpty) {
      return validateBaseUrl(_configuredBaseUrl, releaseMode: false);
    }
    if (isAndroid ?? Platform.isAndroid) {
      return validateBaseUrl('http://10.0.2.2:8080', releaseMode: false);
    }
    return validateBaseUrl('http://localhost:8080', releaseMode: false);
  }

  /// Release 빌드에서 API 요청이 HTTPS만 사용하도록 검증.
  @visibleForTesting
  static String validateBaseUrl(
    String value, {
    bool releaseMode = kReleaseMode,
  }) {
    if (!releaseMode) {
      return value;
    }

    final uri = Uri.tryParse(value);
    if (uri == null || uri.scheme != 'https' || uri.host.isEmpty) {
      throw const AppConfigurationException(
        'Release builds require an HTTPS API URL.',
      );
    }
    return value;
  }
}
