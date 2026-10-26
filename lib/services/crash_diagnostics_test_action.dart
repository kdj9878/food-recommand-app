/// 수동 확인이 끝난 테스트 충돌에 식별자 없는 고정 표식을 추가하는 실행 경계
class CrashDiagnosticsTestAction {
  /// SDK 표식 저장과 강제 충돌 함수를 연결
  const CrashDiagnosticsTestAction({
    required this.setCustomKey,
    required this.crash,
  });

  /// 식별자 없는 테스트 표식 저장 함수
  final Future<void> Function(String key, Object value) setCustomKey;

  /// 실제 SDK 강제 충돌 함수
  final Future<void> Function() crash;

  /// 표식 저장 완료 후 테스트 충돌 호출, 저장 실패 시 충돌 생략
  ///
  /// [internalTest]는 운영 내부 검증 구분용이며 수집 동의·전송 설정 변경 없음
  Future<void> run({required bool internalTest}) async {
    await setCustomKey(
      'test_scenario',
      internalTest ? 'manual_upload_migration' : 'development_crash_test',
    );
    await crash();
  }
}
