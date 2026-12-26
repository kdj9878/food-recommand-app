import 'dart:async';
import 'dart:convert';
import 'dart:io';

import 'package:flutter/foundation.dart';

import '../config/api_constants.dart';
import '../config/development_api_proxy.dart';
import '../models/app_client_metadata.dart';
import '../services/app_version_signals.dart';
import '../services/app_language_controller.dart';

/// 공통 HTTP 클라이언트에 전달하는 API 요청
class ApiRequest {
  /// HTTP 메서드, 대상 URI, 인증과 본문으로 API 요청 생성
  const ApiRequest({
    required this.method,
    required this.uri,
    this.accessToken,
    this.jsonBody,
    this.languageCode,
  });

  /// HTTP 요청 메서드
  final ApiHttpMethod method;

  /// 요청 대상 URI
  final Uri uri;

  /// Bearer 인증에 사용할 Access Token
  final String? accessToken;

  /// JSON으로 인코딩할 요청 본문
  final Map<String, Object?>? jsonBody;

  /// 호출 흐름에서 고정할 콘텐츠 언어. 미지정 시 전송 시작 시점의 선택값 사용
  final String? languageCode;
}

/// 공통 HTTP 클라이언트가 반환하는 API 응답
class ApiResponse {
  /// [statusCode], [body], [headers]로 API 응답 생성
  const ApiResponse({
    required this.statusCode,
    required this.body,
    this.headers = const {},
  });

  /// HTTP 응답 상태 코드
  final int statusCode;

  /// UTF-8로 디코딩한 응답 본문
  final String body;

  /// 소문자 이름으로 정규화한 응답 헤더
  final Map<String, String> headers;

  /// 상태 코드가 2xx 범위인지 여부
  bool get isSuccessful => statusCode >= 200 && statusCode < 300;

  /// 대소문자를 구분하지 않고 응답 헤더 값을 반환
  String? header(String name) => headers[name.toLowerCase()];
}

/// API 요청 전송 구현을 교체하기 위한 경계
abstract interface class ApiClient {
  /// 요청을 전송하고 상태 코드, 본문, 헤더를 반환
  Future<ApiResponse> send(ApiRequest request);
}

/// `HttpClient` 기반 API 요청 전송 구현
class IoApiClient implements ApiClient {
  /// Backend 디버깅 중 브레이크포인트 대기를 허용하는 Debug 제한 시간.
  static const debugTimeout = Duration(minutes: 10);

  /// 사용자 요청이 장시간 멈추지 않도록 적용하는 운영 제한 시간.
  static const productionTimeout = Duration(seconds: 5);

  /// 현재 빌드 모드에 적용할 기본 제한 시간.
  static const defaultTimeout = kDebugMode ? debugTimeout : productionTimeout;

  /// 모든 네트워크 단계에 [timeout]을 적용하는 HTTP 클라이언트 생성.
  ///
  /// Debug 빌드는 Backend 브레이크포인트 대기를 위해 10분, Profile과
  /// Release 빌드는 사용자 요청 보호를 위해 5초를 기본값으로 사용.
  const IoApiClient({
    this.timeout = defaultTimeout,
    this.proxy = const DevelopmentApiProxy(),
    this.appMetadata,
    this.languageController,
  });

  /// 개발·프로파일에서만 적용할 Backend 프록시, 릴리스에서는 무시
  final DevelopmentApiProxy proxy;

  /// 연결, 응답, 본문 수신에 공통 적용하는 제한 시간
  final Duration timeout;

  /// 테스트 또는 별도 세션의 앱 정보, 미지정 시 시작 시 초기화된 공통 정보 사용
  final AppClientMetadata? appMetadata;

  /// 테스트에서 언어 저장 상태를 분리하기 위한 선택적 컨트롤러
  final AppLanguageController? languageController;

  /// 전송 시작 시점의 언어·요청 세대로 HTTP 요청을 보내고 본문·헤더를 반환
  ///
  /// [apiRequest]의 languageCode 지정 시 해당 언어로 고정하며 미지정 시 현재 언어 사용
  /// 응답의 Content-Language가 요청과 다르면 [ApiContentLanguageException] 발생
  /// 응답 언어 헤더가 없으면 기존 서버 호환을 위해 응답 허용
  /// 전송 중 실제 언어가 바뀐 GET은 [ApiLanguageChangedException]으로 응답 폐기
  /// 이미 수행된 쓰기 응답은 언어 변경만으로 폐기하거나 재전송하지 않음
  /// 연결·HTTP 통신 실패는 [ApiConnectionException], 제한 시간 초과는
  /// [ApiTimeoutException]으로 전달하며 완료·실패 시 연결 자원 해제
  @override
  Future<ApiResponse> send(ApiRequest apiRequest) async {
    final language = languageController ?? AppLanguageController.instance;
    final requestLanguage = apiRequest.languageCode ?? language.languageCode;
    final generation = language.generation;
    final proxyDirective = proxy.resolve();
    final client = HttpClient()..connectionTimeout = timeout;
    if (proxyDirective != null) {
      // 프록시 장애 시 직접 연결로 우회하지 않아 차단 검증 결과 보존
      client.findProxy = (_) => proxyDirective;
    }
    try {
      final request = await client
          .openUrl(apiRequest.method.value, apiRequest.uri)
          .timeout(timeout);
      final accessToken = apiRequest.accessToken;
      request.headers.set(HttpHeaders.acceptLanguageHeader, requestLanguage);
      final metadata = appMetadata ?? AppClientMetadata.current;
      if (metadata != null) {
        request.headers.set('X-App-Platform', metadata.platform);
        request.headers.set('X-App-Version', metadata.version);
      }
      if (accessToken != null) {
        request.headers.set(
          HttpHeaders.authorizationHeader,
          'Bearer $accessToken',
        );
      }
      final jsonBody = apiRequest.jsonBody;
      if (jsonBody != null) {
        request.headers.contentType = ContentType.json;
        request.write(jsonEncode(jsonBody));
      }

      final response = await request.close().timeout(timeout);
      if (response.statusCode == HttpStatus.upgradeRequired &&
          apiRequest.uri.path != '/api/app/version-policy') {
        AppVersionSignals.rejectedRequests.value++;
      }
      final body = await response
          .transform(utf8.decoder)
          .join()
          .timeout(timeout);
      final headers = <String, String>{};
      response.headers.forEach((name, values) {
        headers[name.toLowerCase()] = values.join(',');
      });
      final contentLanguage = headers[HttpHeaders.contentLanguageHeader];
      if (contentLanguage != null && contentLanguage != requestLanguage) {
        throw const ApiContentLanguageException();
      }
      if (apiRequest.method == ApiHttpMethod.get &&
          generation != language.generation) {
        throw const ApiLanguageChangedException();
      }
      return ApiResponse(
        statusCode: response.statusCode,
        body: body,
        headers: headers,
      );
    } on SocketException catch (error) {
      throw ApiConnectionException(error);
    } on HttpException catch (error) {
      throw ApiConnectionException(error);
    } on TimeoutException catch (error) {
      throw ApiTimeoutException(error);
    } finally {
      client.close(force: true);
    }
  }
}

/// 선택 언어와 다른 표현을 캐시하거나 표시하지 않도록 전달하는 응답 오류
class ApiContentLanguageException implements Exception {
  /// 기대한 콘텐츠 언어와 응답 언어가 다른 오류 생성
  const ApiContentLanguageException();
}

/// 언어 전환 전에 시작한 조회 결과를 폐기하기 위한 내부 요청 만료 신호
class ApiLanguageChangedException implements Exception {
  /// 조회 중 콘텐츠 언어가 바뀌어 응답을 사용할 수 없는 신호 생성
  const ApiLanguageChangedException();
}

/// 서버 연결 또는 HTTP 연결 계층에서 발생한 오류
class ApiConnectionException implements Exception {
  /// 원본 연결 오류 [cause]를 보존하는 예외 생성
  const ApiConnectionException(this.cause);

  /// 연결 실패의 원본 예외
  final Object cause;
}

/// 제한 시간 안에 API 응답을 받지 못한 오류
class ApiTimeoutException implements Exception {
  /// 원본 시간 초과 오류 [cause]를 보존하는 예외 생성
  const ApiTimeoutException(this.cause);

  /// 시간 초과의 원본 예외
  final Object cause;
}

/// 토큰 갱신이 버전 정책에 의해 거부되어 기존 인증 정보를 유지해야 하는 예외
class AppUpdateRequiredException implements Exception {
  /// 인증 실패와 구분하는 필수 업데이트 예외 생성
  const AppUpdateRequiredException();
}
