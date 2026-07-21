import 'package:flutter/material.dart';

import '../app/app_constants.dart';

typedef CoachSpotlightBuilder = Rect Function(Size size);

/// 실제 화면 위에 반투명 오버레이와 강조 영역을 표시합니다.
class FeatureCoachOverlay extends StatelessWidget {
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
  Widget build(BuildContext context) {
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

    return Stack(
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
                            instruction!,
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
    );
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
