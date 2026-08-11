import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/config/api_config.dart';
import 'package:recommend_food_app/config/api_constants.dart';
import 'package:recommend_food_app/models/auth_provider.dart';
import 'package:recommend_food_app/models/consent_type.dart';
import 'package:recommend_food_app/models/google_profile_data.dart';
import 'package:recommend_food_app/models/sso_account.dart';
import 'package:recommend_food_app/repositories/api_auth_repository.dart';
import 'package:recommend_food_app/repositories/api_client.dart';
import 'package:recommend_food_app/repositories/auth_repository.dart';
import 'package:recommend_food_app/repositories/auth_session_store.dart';
import 'package:recommend_food_app/repositories/sso_authenticator.dart';

void main() {
  test('인증 없이 현재 개인정보 동의 문서를 조회한다', () async {
    final client = _RecordingApiClient(
      responseBody: jsonEncode([
        {
          'id': '11111111-1111-1111-1111-111111111111',
          'type': 'SERVICE_TERMS',
          'version': 'terms-v1',
          'title': '서비스 이용약관',
          'required': true,
          'effectiveAt': '2026-08-06T00:00:00Z',
          'contentUrl': 'https://meochuri.xyz/terms/terms-v1',
        },
      ]),
    );
    final repository = _repository(client);

    final documents = await repository.getConsentDocuments();

    expect(client.lastRequest?.method, ApiHttpMethod.get);
    expect(client.lastRequest?.uri.path, '/api/privacy/consent-documents');
    expect(client.lastRequest?.accessToken, isNull);
    expect(documents, hasLength(1));
    expect(documents.single.type, ConsentType.serviceTerms);
    expect(documents.single.required, isTrue);
    expect(documents.single.effectiveAt, DateTime.utc(2026, 8, 6));
    expect(
      documents.single.contentUrl,
      Uri.parse('https://meochuri.xyz/terms/terms-v1'),
    );
  });

  test('인증 회원의 현재 선택 동의 상태를 조회한다', () async {
    final client = _RecordingApiClient(
      responseBody: jsonEncode([
        {
          'documentId': '22222222-2222-2222-2222-222222222222',
          'type': 'PERSONALIZED_ADS',
          'version': 'ads-v1',
          'title': '맞춤형 광고 활용 동의',
          'contentUrl': 'https://meochuri.xyz/privacy/ads-v1',
          'effectiveAt': '2026-08-01T00:00:00Z',
          'agreed': false,
          'decidedAt': null,
        },
      ]),
    );
    final store = MemoryAuthSessionStore()..saveAccessToken('access-token');
    final repository = _repository(client, store: store);

    final consents = await repository.getOptionalConsents();

    expect(client.lastRequest?.uri.path, '/api/me/privacy/optional-consents');
    expect(client.lastRequest?.accessToken, 'access-token');
    expect(consents.single.type, ConsentType.personalizedAds);
    expect(consents.single.agreed, isFalse);
    expect(consents.single.decidedAt, isNull);
  });

  test('인증 회원에게 동의가 필요한 현재 필수 문서를 조회한다', () async {
    final client = _RecordingApiClient(
      responseBody: jsonEncode([
        {
          'id': '33333333-3333-3333-3333-333333333333',
          'type': 'SERVICE_TERMS',
          'version': 'terms-v2',
          'title': '서비스 이용약관',
          'required': true,
          'effectiveAt': '2026-08-10T00:00:00Z',
          'contentUrl': 'https://meochuri.xyz/terms/terms-v2',
        },
      ]),
    );
    final store = MemoryAuthSessionStore()..saveAccessToken('access-token');
    final repository = _repository(client, store: store);

    final documents = await repository.getPendingRequiredConsents();

    expect(client.lastRequest?.uri.path, '/api/me/privacy/required-consents');
    expect(client.lastRequest?.accessToken, 'access-token');
    expect(documents.single.version, 'terms-v2');
  });

  test('현재 필수 문서 ID 목록으로 동의를 저장한다', () async {
    final client = _RecordingApiClient(responseBody: '');
    final store = MemoryAuthSessionStore()..saveAccessToken('access-token');
    final repository = _repository(client, store: store);

    await repository.agreeToRequiredConsents([
      '33333333-3333-3333-3333-333333333333',
    ]);

    expect(client.lastRequest?.method, ApiHttpMethod.put);
    expect(client.lastRequest?.uri.path, '/api/me/privacy/required-consents');
    expect(client.lastRequest?.jsonBody, {
      'documentIds': ['33333333-3333-3333-3333-333333333333'],
    });
  });

  test('선택 동의 결정을 문서 ID 경로에 저장한다', () async {
    final client = _RecordingApiClient(
      responseBody: jsonEncode({
        'documentId': '22222222-2222-2222-2222-222222222222',
        'type': 'CRASH_DIAGNOSTICS',
        'version': 'crash-v1',
        'title': '오류 진단 정보 활용 동의',
        'contentUrl': 'https://meochuri.xyz/privacy/crash-v1',
        'effectiveAt': '2026-08-01T00:00:00Z',
        'agreed': true,
        'decidedAt': '2026-08-10T01:02:03Z',
      }),
    );
    final store = MemoryAuthSessionStore()..saveAccessToken('access-token');
    final repository = _repository(client, store: store);

    final result = await repository.updateOptionalConsent(
      documentId: '22222222-2222-2222-2222-222222222222',
      agreed: true,
    );

    expect(client.lastRequest?.method, ApiHttpMethod.put);
    expect(
      client.lastRequest?.uri.path,
      '/api/me/privacy/optional-consents/'
      '22222222-2222-2222-2222-222222222222',
    );
    expect(client.lastRequest?.jsonBody, {'agreed': true});
    expect(result.agreed, isTrue);
    expect(result.decidedAt, DateTime.utc(2026, 8, 10, 1, 2, 3));
  });

  test('개인정보 동의 목록의 잘못된 항목 형식을 거부한다', () async {
    final repository = _repository(
      _RecordingApiClient(
        responseBody: jsonEncode([
          {'type': 'UNKNOWN'},
        ]),
      ),
    );

    await expectLater(
      repository.getConsentDocuments(),
      throwsA(isA<AuthException>()),
    );
  });
}

ApiAuthRepository _repository(
  ApiClient client, {
  MemoryAuthSessionStore? store,
}) {
  return ApiAuthRepository(
    authenticator: const _UnusedAuthenticator(),
    deviceId: 'device-1',
    platform: 'android',
    apiConfig: const ApiConfig(baseUrl: 'https://api.example.com'),
    sessionStore: store ?? MemoryAuthSessionStore(),
    apiClient: client,
  );
}

class _RecordingApiClient implements ApiClient {
  _RecordingApiClient({required this.responseBody});

  final String responseBody;
  ApiRequest? lastRequest;

  @override
  Future<ApiResponse> send(ApiRequest request) async {
    lastRequest = request;
    return ApiResponse(statusCode: 200, body: responseBody);
  }
}

class _UnusedAuthenticator implements SsoAuthenticator {
  const _UnusedAuthenticator();

  @override
  Future<GoogleProfileData> requestGoogleProfileData() {
    throw UnsupportedError('이 테스트에서는 Google 프로필을 사용하지 않습니다.');
  }

  @override
  Future<SsoAccount?> authenticate(AuthProvider provider) {
    throw UnsupportedError('이 테스트에서는 SSO 인증기를 사용하지 않습니다.');
  }

  @override
  Future<void> signOut() async {}
}
