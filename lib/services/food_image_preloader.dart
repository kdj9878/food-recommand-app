import 'dart:async';

/// 현재 음식과 다음 두 음식의 이미지를 한 번에 하나씩 준비하는 큐
///
/// 이동·목록 갱신 시 아직 시작하지 않은 요청은 최신 범위로 교체.
/// 이미 시작한 요청은 취소하지 않으며 실패는 화면 조회에 전파하지 않음.
class FoodImagePreloader {
  /// 표시 위젯과 같은 캐시 키를 사용하는 [loadImage]로 큐 생성
  FoodImagePreloader({required Future<void> Function(String url) loadImage})
    : _loadImage = loadImage;

  final Future<void> Function(String url) _loadImage;
  List<String> _targets = const [];
  final Set<String> _attempted = {};
  bool _running = false;
  bool _disposed = false;

  /// [currentIndex]부터 최대 세 항목을 현재 이미지 우선으로 준비
  ///
  /// 빈 URL·중복 URL은 제외. 같은 범위에서는 성공·실패 요청 모두 중복 실행하지
  /// 않으며 범위에서 제외됐다가 다시 들어온 URL은 재시도 가능.
  /// 빈 목록 또는 유효하지 않은 위치는 대기 요청을 비우며 종료 후 호출은 무시.
  void update({required List<String> urls, required int currentIndex}) {
    if (_disposed) return;
    _targets = currentIndex < 0 || currentIndex >= urls.length
        ? const []
        : urls
              .skip(currentIndex)
              .take(3)
              .where((url) => url.isNotEmpty)
              .toSet()
              .toList(growable: false);
    _attempted.retainAll(_targets);
    if (!_running) unawaited(_drain());
  }

  Future<void> _drain() async {
    _running = true;
    try {
      while (!_disposed) {
        final remaining = _targets.where((url) => !_attempted.contains(url));
        if (remaining.isEmpty) return;
        final url = remaining.first;
        _attempted.add(url);
        try {
          await _loadImage(url);
        } catch (_) {
          // 사전 로딩 실패는 실제 표시 시의 오류 플레이스홀더에 위임
        }
      }
    } finally {
      _running = false;
    }
  }

  /// 대기 요청을 버리고 실행 중 요청 완료 후 추가 작업 차단
  void dispose() {
    _disposed = true;
    _targets = const [];
    _attempted.clear();
  }
}
