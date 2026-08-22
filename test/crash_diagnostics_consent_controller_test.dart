import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/app/global_error_handler.dart';

void main() {
  test('동의 시 미동의 기간 보고서를 삭제한 뒤 수집을 활성화', () async {
    final client = _FakeCrashDiagnosticsClient();
    final controller = CrashDiagnosticsConsentController(client);

    await controller.apply(true);

    expect(client.calls, ['deleteUnsentReports', 'setCollectionEnabled:true']);
  });

  test('미동의와 철회 시 수집을 비활성화한 뒤 미전송 보고서를 삭제', () async {
    final client = _FakeCrashDiagnosticsClient();
    final controller = CrashDiagnosticsConsentController(client);

    await controller.apply(false);

    expect(client.calls, ['setCollectionEnabled:false', 'deleteUnsentReports']);
  });
}

/// Crashlytics SDK 호출 순서를 기록하는 테스트 클라이언트.
class _FakeCrashDiagnosticsClient implements CrashDiagnosticsClient {
  /// 발생한 SDK 호출의 순서.
  final calls = <String>[];

  @override
  /// 미전송 보고서 삭제 호출 기록.
  Future<void> deleteUnsentReports() async {
    calls.add('deleteUnsentReports');
  }

  @override
  /// [enabled] 수집 설정 변경 호출 기록.
  Future<void> setCollectionEnabled(bool enabled) async {
    calls.add('setCollectionEnabled:$enabled');
  }
}
