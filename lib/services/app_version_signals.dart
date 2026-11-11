import 'package:flutter/foundation.dart';

/// HTTP 426을 인증 오류와 구분해 앱 전체 업데이트 게이트로 전달하는 신호
abstract final class AppVersionSignals {
  /// 보호 API가 구버전 요청을 거부한 횟수, 동시 거부도 누락하지 않는 알림 값
  static final rejectedRequests = ValueNotifier<int>(0);
}
