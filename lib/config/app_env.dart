import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';

import 'api_config.dart';
import 'build_features.dart';

/// Flutter 앱 시작 시 로드하는 env 설정.
class AppEnv {
  /// env 값을 생성
  const AppEnv(this._values);

  /// 빌드 환경에 맞는 asset을 읽어 Google 로그인과 API 설정 생성
  ///
  /// 개발 빌드는 `.env`, 운영 빌드는 `.env.prod` 사용
  /// [path] 지정 시 해당 파일을 사용하고 [bundle] 미지정 시 앱 asset 사용
  /// 운영 설정 누락 시 개발 ID로 대체하지 않고 [AppConfigurationException] 발생
  static Future<AppEnv> load({
    String? path,
    bool useDevelopmentEnvironment = BuildFeatures.usesDevelopmentFirebase,
    AssetBundle? bundle,
  }) async {
    final assetPath =
        path ?? (useDevelopmentEnvironment ? '.env' : '.env.prod');
    try {
      final content = await (bundle ?? rootBundle).loadString(assetPath);
      final env = AppEnv(_parse(content));
      if (!useDevelopmentEnvironment &&
          (env.googleClientId.isEmpty || env.googleServerClientId.isEmpty)) {
        throw const AppConfigurationException('운영 Google 로그인 설정이 필요합니다.');
      }
      return env;
    } on FlutterError {
      if (!useDevelopmentEnvironment) {
        throw const AppConfigurationException('운영 환경 설정 파일이 필요합니다.');
      }
      return const AppEnv({});
    }
  }

  final Map<String, String> _values;

  /// Google OAuth 클라이언트 ID.
  String get googleClientId => _values['GOOGLE_CLIENT_ID'] ?? '';

  /// 서버 검증용 Google OAuth 클라이언트 ID.
  String get googleServerClientId => _values['GOOGLE_SERVER_CLIENT_ID'] ?? '';

  /// 백엔드 API 기본 URL.
  String get apiBaseUrl => _values['API_BASE_URL'] ?? '';

  /// 운영 Android AdMob 앱 식별자
  String get androidAdMobAppId => _values['ADMOB_ANDROID_APP_ID'] ?? '';

  /// 운영 Android 음식 상세 배너 광고 단위
  String get androidBannerAdUnitId => _values['ADMOB_ANDROID_BANNER_ID'] ?? '';

  /// 운영 Android 추천 목록 전면 광고 단위
  String get androidInterstitialAdUnitId =>
      _values['ADMOB_ANDROID_INTERSTITIAL_ID'] ?? '';

  /// 운영 iOS 음식 상세 배너 광고 단위
  String get iosBannerAdUnitId => _values['ADMOB_IOS_BANNER_ID'] ?? '';

  /// 운영 iOS 추천 목록 전면 광고 단위
  String get iosInterstitialAdUnitId =>
      _values['ADMOB_IOS_INTERSTITIAL_ID'] ?? '';

  static Map<String, String> _parse(String content) {
    final values = <String, String>{};
    for (final rawLine in content.split('\n')) {
      final line = rawLine.trim();
      if (line.isEmpty || line.startsWith('#') || line.startsWith('//')) {
        continue;
      }

      final separatorIndex = line.indexOf('=');
      if (separatorIndex <= 0) {
        continue;
      }

      final key = line.substring(0, separatorIndex).trim();
      final value = line.substring(separatorIndex + 1).trim();
      values[key] = _unquote(value);
    }
    return values;
  }

  static String _unquote(String value) {
    if (value.length < 2) {
      return value;
    }
    final startsWithSingleQuote = value.startsWith("'");
    final startsWithDoubleQuote = value.startsWith('"');
    if ((startsWithSingleQuote && value.endsWith("'")) ||
        (startsWithDoubleQuote && value.endsWith('"'))) {
      return value.substring(1, value.length - 1);
    }
    return value;
  }
}
