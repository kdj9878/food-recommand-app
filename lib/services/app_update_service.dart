import 'dart:convert';

import 'package:package_info_plus/package_info_plus.dart';

import '../config/api_config.dart';
import '../config/api_constants.dart';
import '../config/app_env.dart';
import '../models/app_client_metadata.dart';
import '../repositories/api_client.dart';

/// 버전 정책 API가 성공·비활성 이외 상태를 반환한 오류
class AppVersionPolicyException implements Exception {
  /// 본문과 인증 정보 없이 HTTP 상태만 보존하는 오류 생성
  const AppVersionPolicyException(this.statusCode);

  /// 버전 정책 조회의 HTTP 응답 상태
  final int statusCode;
}

/// 새 공개 버전, 필수 업데이트 여부와 이동 주소
class AppUpdate {
  /// 서버 정책으로 판정한 업데이트 안내 생성
  const AppUpdate({
    required this.version,
    required this.storeUrl,
    this.isRequired = false,
  });

  /// 최신 공개 버전 번호
  final String version;

  /// HTTPS App Store 또는 Google Play 앱 상세 주소
  final Uri storeUrl;

  /// 최소 지원 버전 미만으로 앱 사용 제한이 필요한지 여부
  final bool isRequired;
}

/// 서버에서 매번 최신 버전 정책을 조회하는 서비스
class AppUpdateService {
  /// [metadata]의 설치 버전을 정책과 비교하는 서비스 생성
  AppUpdateService({
    required this.metadata,
    this.apiConfig = const ApiConfig(),
    this.apiClient = const IoApiClient(timeout: Duration(seconds: 5)),
  }) {
    if (!const {'ios', 'android'}.contains(metadata.platform)) {
      throw ArgumentError.value(metadata.platform, 'platform');
    }
    AppReleaseVersion.parse(metadata.version);
  }

  /// 플랫폼과 설치 공개 버전
  final AppClientMetadata metadata;

  /// 정책 조회 서버 설정
  final ApiConfig apiConfig;

  /// 인증 없이 정책을 조회할 HTTP 클라이언트
  final ApiClient apiClient;

  /// 패키지 정보와 앱 환경을 읽고 공통 HTTP 클라이언트에 버전 헤더 설정
  ///
  /// 플랫폼·설치 버전을 읽지 못하거나 잘못된 배포 설정이면 예외 발생
  static Future<AppUpdateService> create({required String platform}) async {
    final info = await PackageInfo.fromPlatform();
    final env = await AppEnv.load();
    final metadata = AppClientMetadata(
      platform: platform,
      version: info.version,
    );
    AppClientMetadata.current = metadata;
    return AppUpdateService(
      metadata: metadata,
      apiConfig: ApiConfig(baseUrl: env.apiBaseUrl),
    );
  }

  /// 최신 정책으로 선택·필수 업데이트를 판정하고, 최신 버전 또는 비활성이면 null
  ///
  /// 조회 실패, 잘못된 버전·스토어 주소·응답은 예외 발생
  /// 호출자는 정책 확인 실패 상태를 유지하고 재시도 제공 필요
  Future<AppUpdate?> checkForUpdate() async {
    final response = await apiClient
        .send(
          ApiRequest(
            method: ApiHttpMethod.get,
            uri: Uri.parse(
              '${apiConfig.baseUrl}/api/app/version-policy',
            ).replace(queryParameters: {'platform': metadata.platform}),
          ),
        )
        .timeout(const Duration(seconds: 5));
    if (response.statusCode == 204) return null;
    if (response.statusCode != 200) {
      throw AppVersionPolicyException(response.statusCode);
    }
    final json = jsonDecode(response.body);
    if (json is! Map<String, dynamic> ||
        json['latestVersion'] is! String ||
        json['minimumSupportedVersion'] is! String ||
        json['storeUrl'] is! String) {
      throw const FormatException('Invalid version policy');
    }
    final latest = AppReleaseVersion.parse(json['latestVersion'] as String);
    final minimum = AppReleaseVersion.parse(
      json['minimumSupportedVersion'] as String,
    );
    final installed = AppReleaseVersion.parse(metadata.version);
    final url = Uri.parse(json['storeUrl'] as String);
    final expectedHost = metadata.platform == 'ios'
        ? 'apps.apple.com'
        : 'play.google.com';
    if (minimum.compareTo(latest) > 0 ||
        url.scheme != 'https' ||
        url.host != expectedHost ||
        url.userInfo.isNotEmpty) {
      throw const FormatException('Invalid version policy');
    }
    if (installed.compareTo(latest) >= 0) return null;
    return AppUpdate(
      version: json['latestVersion'] as String,
      storeUrl: url,
      isRequired: installed.compareTo(minimum) < 0,
    );
  }
}
