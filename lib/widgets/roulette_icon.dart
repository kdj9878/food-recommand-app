import 'dart:math' as math;

import 'package:flutter/material.dart';

/// 룰렛 바퀴와 포인터를 그리는 아이콘입니다.
class RouletteIcon extends StatelessWidget {
  /// 크기와 색상을 지정하여 룰렛 아이콘을 만듭니다.
  const RouletteIcon({this.size = 28, required this.color, super.key});

  /// 아이콘의 가로·세로 크기
  final double size;

  /// 룰렛 선과 포인터에 적용할 색상
  final Color color;

  @override
  Widget build(BuildContext context) {
    return CustomPaint(
      size: Size.square(size),
      painter: _RouletteIconPainter(color),
    );
  }
}

class _RouletteIconPainter extends CustomPainter {
  const _RouletteIconPainter(this.color);

  final Color color;

  @override
  void paint(Canvas canvas, Size size) {
    final center = Offset(size.width / 2, size.height * 0.56);
    final radius = size.shortestSide * 0.34;
    final stroke = Paint()
      ..color = color
      ..style = PaintingStyle.stroke
      ..strokeWidth = size.shortestSide * 0.08
      ..strokeCap = StrokeCap.round;

    canvas.drawCircle(center, radius, stroke);
    for (var index = 0; index < 6; index++) {
      final angle = index * math.pi / 3;
      canvas.drawLine(
        center,
        center + Offset(math.cos(angle), math.sin(angle)) * radius,
        stroke,
      );
    }
    canvas.drawCircle(
      center,
      size.shortestSide * 0.055,
      Paint()..color = color,
    );

    final pointer = Path()
      ..moveTo(size.width / 2, size.height * 0.02)
      ..lineTo(size.width * 0.38, size.height * 0.24)
      ..lineTo(size.width * 0.62, size.height * 0.24)
      ..close();
    canvas.drawPath(pointer, Paint()..color = color);
  }

  @override
  bool shouldRepaint(_RouletteIconPainter oldDelegate) =>
      oldDelegate.color != color;
}
