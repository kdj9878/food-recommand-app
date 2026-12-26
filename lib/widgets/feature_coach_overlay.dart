import '../l10n/l10n.dart';

import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';

import '../app/app_constants.dart';

/// 화면 크기를 기준으로 튜토리얼 강조 영역을 계산
typedef CoachSpotlightBuilder = Rect Function(Size size);

/// 감싼 위젯의 화면 좌표를 튜토리얼 강조 영역으로 전달.
class CoachSpotlightTarget extends SingleChildRenderObjectWidget {
  /// 좌표 변경 콜백과 강조 대상 자식 위젯 생성
  const CoachSpotlightTarget({
    required this.onRectChanged,
    required super.child,
    super.key,
  });

  /// 대상 위젯의 화면 좌표가 변경될 때 호출
  final ValueChanged<Rect> onRectChanged;

  @override
  RenderObject createRenderObject(BuildContext context) {
    return _RenderCoachSpotlightTarget(
      onRectChanged,
      _CoachOverlayScope.maybeOf(context)?.overlayKey,
    );
  }

  @override
  void updateRenderObject(BuildContext context, RenderObject renderObject) {
    final target = renderObject as _RenderCoachSpotlightTarget;
    target
      ..onRectChanged = onRectChanged
      ..overlayKey = _CoachOverlayScope.maybeOf(context)?.overlayKey;
  }
}

class _RenderCoachSpotlightTarget extends RenderProxyBox {
  _RenderCoachSpotlightTarget(this.onRectChanged, this.overlayKey);

  ValueChanged<Rect> onRectChanged;
  GlobalKey? overlayKey;
  Rect? _lastRect;
  Rect? _pendingRect;

  @override
  void paint(PaintingContext context, Offset offset) {
    super.paint(context, offset);
    final overlayRenderObject = overlayKey?.currentContext?.findRenderObject();
    final nextRect =
        localToGlobal(
          Offset.zero,
          ancestor: overlayRenderObject is RenderBox
              ? overlayRenderObject
              : null,
        ) &
        size;
    if (_lastRect == nextRect || _pendingRect == nextRect) {
      return;
    }
    _pendingRect = nextRect;
    WidgetsBinding.instance.addPostFrameCallback((_) {
      final rect = _pendingRect;
      _pendingRect = null;
      if (rect == null || _lastRect == rect || !attached) {
        return;
      }
      _lastRect = rect;
      onRectChanged(rect);
    });
  }
}

/// 실제 화면 위에 반투명 오버레이와 강조 영역을 표시.
class FeatureCoachOverlay extends StatefulWidget {
  /// 화면, 강조 영역, 안내 문구와 건너뛰기 동작으로 튜토리얼 생성
  const FeatureCoachOverlay({
    required this.child,
    required this.isVisible,
    required this.spotlightBuilder,
    required this.message,
    required this.onSkip,
    this.instruction,
    this.spotlightPadding = 8,
    super.key,
  });

  /// 오버레이 아래에 표시할 실제 화면
  final Widget child;

  /// 튜토리얼 오버레이 표시 여부
  final bool isVisible;

  /// 현재 화면 크기로 강조 영역을 계산하는 함수
  final CoachSpotlightBuilder spotlightBuilder;

  /// 강조 영역 주변에 표시할 안내 문구
  final String message;

  /// 기본 안내 아래에 표시할 보충 문구
  final String? instruction;

  /// 사용자가 안내를 건너뛸 때 실행할 콜백
  final VoidCallback onSkip;

  /// 강조 대상 바깥에 추가할 여백
  final double spotlightPadding;

  @override
  State<FeatureCoachOverlay> createState() => _FeatureCoachOverlayState();
}

class _FeatureCoachOverlayState extends State<FeatureCoachOverlay> {
  final GlobalKey _overlayKey = GlobalKey();

  @override
  Widget build(BuildContext context) {
    final child = widget.child;
    final isVisible = widget.isVisible;
    final spotlightBuilder = widget.spotlightBuilder;
    final message = widget.message;
    final instruction = widget.instruction;
    final onSkip = widget.onSkip;
    final spotlightPadding = widget.spotlightPadding;
    final screenSize = MediaQuery.sizeOf(context);
    final screenPadding = MediaQuery.paddingOf(context);
    final spotlight = spotlightBuilder(screenSize);
    final spotlightRRect = RRect.fromRectAndRadius(
      spotlight.inflate(spotlightPadding),
      const Radius.circular(24),
    );
    final isBottomSpotlight = spotlight.center.dy > screenSize.height * 0.72;
    // 상단의 작은 강조 대상은 안전 영역 높이와 관계없이 아래에 건너뛰기 배치
    final isTopSpotlight = spotlight.bottom < screenSize.height * 0.5;
    final skipTop = isBottomSpotlight
        ? screenPadding.top + 6
        : isTopSpotlight
        ? spotlightRRect.bottom + 12
        : (spotlight.top - 44).clamp(screenPadding.top + 2, double.infinity);
    final skipRight = (screenSize.width - spotlightRRect.right).clamp(
      12.0,
      double.infinity,
    );
    final messageBottom = isBottomSpotlight
        ? screenSize.height - spotlight.top + 16
        : screenPadding.bottom + 4;

    return _CoachOverlayScope(
      overlayKey: _overlayKey,
      child: Stack(
        key: _overlayKey,
        children: [
          child,
          if (isVisible) ...[
            Positioned.fill(
              child: IgnorePointer(
                child: CustomPaint(
                  painter: _CoachOverlayPainter(spotlight: spotlightRRect),
                ),
              ),
            ),
            Positioned.fill(
              child: _SpotlightPointerBarrier(spotlight: spotlightRRect),
            ),
            Positioned.fromRect(
              rect: spotlight,
              child: const IgnorePointer(
                child: SizedBox(key: ValueKey('featureCoachSpotlight')),
              ),
            ),
            Positioned(
              top: skipTop,
              right: skipRight,
              child: SizedBox(
                height: 36,
                child: TextButton(
                  onPressed: onSkip,
                  style: TextButton.styleFrom(
                    backgroundColor: const Color(0xDFFFFFFF),
                    foregroundColor: AppColors.ink,
                    minimumSize: const Size(0, 36),
                    padding: const EdgeInsets.symmetric(horizontal: 14),
                    tapTargetSize: MaterialTapTargetSize.shrinkWrap,
                  ),
                  child: Text(
                    context.l10n.skip,
                    style: TextStyle(fontWeight: FontWeight.w900),
                  ),
                ),
              ),
            ),
            Positioned(
              left: 22,
              right: 22,
              bottom: messageBottom,
              child: IgnorePointer(
                child: KeyedSubtree(
                  key: const ValueKey('featureCoachMessage'),
                  child: DecoratedBox(
                    decoration: BoxDecoration(
                      color: Colors.white,
                      borderRadius: BorderRadius.circular(20),
                      boxShadow: const [
                        BoxShadow(
                          color: Color(0x33000000),
                          blurRadius: 22,
                          offset: Offset(0, 10),
                        ),
                      ],
                    ),
                    child: Padding(
                      padding: const EdgeInsets.all(18),
                      child: Column(
                        mainAxisSize: MainAxisSize.min,
                        children: [
                          Text(
                            message,
                            textAlign: TextAlign.center,
                            style: const TextStyle(
                              color: AppColors.ink,
                              fontSize: 17,
                              fontWeight: FontWeight.w900,
                              decoration: TextDecoration.none,
                            ),
                          ),
                          if (instruction != null) ...[
                            const SizedBox(height: 7),
                            Text(
                              instruction,
                              textAlign: TextAlign.center,
                              style: const TextStyle(
                                color: AppColors.muted,
                                fontSize: 13,
                                fontWeight: FontWeight.w700,
                                decoration: TextDecoration.none,
                              ),
                            ),
                          ],
                        ],
                      ),
                    ),
                  ),
                ),
              ),
            ),
          ],
        ],
      ),
    );
  }
}

class _CoachOverlayScope extends InheritedWidget {
  const _CoachOverlayScope({required this.overlayKey, required super.child});

  final GlobalKey overlayKey;

  static _CoachOverlayScope? maybeOf(BuildContext context) {
    return context.dependOnInheritedWidgetOfExactType<_CoachOverlayScope>();
  }

  @override
  bool updateShouldNotify(_CoachOverlayScope oldWidget) {
    return overlayKey != oldWidget.overlayKey;
  }
}

/// 강조 영역 밖의 포인터 입력만 소비해 아래 화면으로 전달되지 않게 .
class _SpotlightPointerBarrier extends LeafRenderObjectWidget {
  const _SpotlightPointerBarrier({required this.spotlight});

  final RRect spotlight;

  @override
  RenderObject createRenderObject(BuildContext context) {
    return _RenderSpotlightPointerBarrier(spotlight: spotlight);
  }

  @override
  void updateRenderObject(
    BuildContext context,
    _RenderSpotlightPointerBarrier renderObject,
  ) {
    renderObject.spotlight = spotlight;
  }
}

class _RenderSpotlightPointerBarrier extends RenderBox {
  _RenderSpotlightPointerBarrier({required RRect spotlight})
    : _spotlight = spotlight;

  RRect _spotlight;

  set spotlight(RRect value) {
    if (_spotlight == value) {
      return;
    }
    _spotlight = value;
  }

  @override
  void performLayout() {
    size = constraints.biggest;
  }

  @override
  bool hitTestSelf(Offset position) {
    return !_spotlight.contains(position);
  }
}

class _CoachOverlayPainter extends CustomPainter {
  const _CoachOverlayPainter({required this.spotlight});

  final RRect spotlight;

  @override
  void paint(Canvas canvas, Size size) {
    final overlayPath = Path()
      ..fillType = PathFillType.evenOdd
      ..addRect(Offset.zero & size)
      ..addRRect(spotlight);
    canvas.drawPath(overlayPath, Paint()..color = const Color(0xA6000000));
    canvas.drawRRect(
      spotlight,
      Paint()
        ..color = Colors.white
        ..style = PaintingStyle.stroke
        ..strokeWidth = 3,
    );
  }

  @override
  bool shouldRepaint(_CoachOverlayPainter oldDelegate) {
    return spotlight != oldDelegate.spotlight;
  }
}
