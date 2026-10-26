import 'package:flutter/foundation.dart';

/// 개발·프로파일 실행에서 광고 요청별 동의 상태와 수명주기를 연결하는 진단 로그
///
/// 실행 내 순번만 사용하며 릴리스에서는 출력 생략. 광고 응답·사용자·기기 식별자 제외
class AdLifecycleTrace {
  /// 요청 시작 시점의 광고 형식, 세대, 비개인화 설정 고정
  AdLifecycleTrace({
    required this.format,
    required this.revision,
    required this.nonPersonalized,
  }) : id = ++_nextId;

  static int _nextId = 0;

  /// 앱 실행 내 광고 요청 순번
  final int id;

  /// 광고 형식
  final String format;

  /// 요청 시작 당시 동의 세대
  final int revision;

  /// 요청에 지정한 비개인화 설정
  final bool nonPersonalized;

  /// SDK 콜백 또는 앱의 처리 의도를 시각과 함께 출력
  ///
  /// [event]와 [reason]에는 고정된 개발용 문구만 전달
  void log(String event, {String? reason}) {
    if (kReleaseMode) return;
    debugPrint(
      '[AdLifecycle] ${DateTime.now().toUtc().toIso8601String()} '
      '$format #$id revision=$revision npa=${nonPersonalized ? 1 : 0} '
      '$event${reason == null ? '' : ' reason=$reason'}',
    );
  }
}
