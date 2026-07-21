import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';

import '../app/app_constants.dart';

typedef CoachSpotlightBuilder = Rect Function(Size size);

/// 감싼 위젯의 화면 좌표를 튜토리얼 강조 영역으로 전달합니다.
class CoachSpotlightTarget extends SingleChildRenderObjectWidget {
  const CoachSpotlightTarget({
    required this.onRectChanged,
    required super.child,
    super.key,
  });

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

/// 실제 화면 위에 반투명 오버레이와 강조 영역을 표시합니다.
class FeatureCoachOverlay extends StatefulWidget {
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

  final Widget child;
  final bool isVisible;
  final CoachSpotlightBuilder spotlightBuilder;
  final String message;
  final String? instruction;
  final VoidCallback onSkip;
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
    final isBottomSpotlight = spotlight.center.dy > screenSize.height * 0.72;
    final isTopSpotlight = spotlight.top < screenPadding.top + 72;
    final skipTop = isBottomSpotlight
        ? screenPadding.top + 6
        : isTopSpotlight
        ? spotlight.bottom + 12
        : (spotlight.top - 44).clamp(screenPadding.top + 2, double.infinity);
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
                  painter: _CoachOverlayPainter(
                    spotlight: spotlight,
                    spotlightPadding: spotlightPadding,
                  ),
                ),
              ),
            ),
            Positioned.fill(
              child: _SpotlightPointerBarrier(
                spotlight: spotlight,
                spotlightPadding: spotlightPadding,
              ),
            ),
            Positioned.fromRect(
              rect: spotlight,
              child: const IgnorePointer(
                child: SizedBox(key: ValueKey('featureCoachSpotlight')),
              ),
            ),
            Positioned(
              top: skipTop,
              right: 12,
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
                  child: const Text(
                    '건너뛰기',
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

/// 강조 영역 밖의 포인터 입력만 소비해 아래 화면으로 전달되지 않게 합니다.
class _SpotlightPointerBarrier extends LeafRenderObjectWidget {
  const _SpotlightPointerBarrier({
    required this.spotlight,
    required this.spotlightPadding,
  });

  final Rect spotlight;
  final double spotlightPadding;

  @override
  RenderObject createRenderObject(BuildContext context) {
    return _RenderSpotlightPointerBarrier(
      spotlight: spotlight,
      spotlightPadding: spotlightPadding,
    );
  }

  @override
  void updateRenderObject(
    BuildContext context,
    _RenderSpotlightPointerBarrier renderObject,
  ) {
    renderObject
      ..spotlight = spotlight
      ..spotlightPadding = spotlightPadding;
  }
}

class _RenderSpotlightPointerBarrier extends RenderBox {
  _RenderSpotlightPointerBarrier({
    required Rect spotlight,
    required double spotlightPadding,
  }) : _spotlight = spotlight,
       _spotlightPadding = spotlightPadding;

  Rect _spotlight;
  double _spotlightPadding;

  set spotlight(Rect value) {
    if (_spotlight == value) {
      return;
    }
    _spotlight = value;
  }

  set spotlightPadding(double value) {
    if (_spotlightPadding == value) {
      return;
    }
    _spotlightPadding = value;
  }

  @override
  void performLayout() {
    size = constraints.biggest;
  }

  @override
  bool hitTestSelf(Offset position) {
    final spotlightRRect = RRect.fromRectAndRadius(
      _spotlight.inflate(_spotlightPadding),
      const Radius.circular(24),
    );
    return !spotlightRRect.contains(position);
  }
}

class _CoachOverlayPainter extends CustomPainter {
  const _CoachOverlayPainter({
    required this.spotlight,
    required this.spotlightPadding,
  });

  final Rect spotlight;
  final double spotlightPadding;

  @override
  void paint(Canvas canvas, Size size) {
    final spotlightRRect = RRect.fromRectAndRadius(
      spotlight.inflate(spotlightPadding),
      const Radius.circular(24),
    );
    final overlayPath = Path()
      ..fillType = PathFillType.evenOdd
      ..addRect(Offset.zero & size)
      ..addRRect(spotlightRRect);
    canvas.drawPath(overlayPath, Paint()..color = const Color(0xA6000000));
    canvas.drawRRect(
      spotlightRRect,
      Paint()
        ..color = Colors.white
        ..style = PaintingStyle.stroke
        ..strokeWidth = 3,
    );
  }

  @override
  bool shouldRepaint(_CoachOverlayPainter oldDelegate) {
    return spotlight != oldDelegate.spotlight ||
        spotlightPadding != oldDelegate.spotlightPadding;
  }
}
