import 'package:flutter/material.dart';

/// SSO 로그인 버튼에 표시할 인증 제공자 정보.
class AuthProvider {
  /// 인증 제공자 정보를 생성
  const AuthProvider({
    required this.id,
    required this.label,
    required this.icon,
  });

  /// 구글 로그인 제공자.
  static const google = AuthProvider(
    id: 'google',
    label: 'Google',
    icon: _GoogleLogo(),
  );

  /// Apple 로그인 제공자.
  static const apple = AuthProvider(
    id: 'apple',
    label: 'Apple',
    icon: Icon(Icons.apple, size: 20),
  );

  /// [platform]에서 노출할 인증 제공자 목록.
  ///
  /// iOS에서는 Google과 Apple을 함께 제공하고 나머지 플랫폼에서는 Google만 제공.
  static List<AuthProvider> availableFor(TargetPlatform platform) {
    if (platform == TargetPlatform.iOS) {
      return const [google, apple];
    }
    return const [google];
  }

  /// 인증 제공자 식별자.
  final String id;

  /// 로그인 버튼에 표시할 인증 제공자 이름.
  final String label;

  /// 로그인 버튼에 표시할 아이콘.
  final Widget icon;
}

class _GoogleLogo extends StatelessWidget {
  const _GoogleLogo();

  @override
  Widget build(BuildContext context) {
    return const SizedBox.square(
      dimension: 18,
      child: CustomPaint(painter: _GoogleLogoPainter()),
    );
  }
}

class _GoogleLogoPainter extends CustomPainter {
  const _GoogleLogoPainter();

  @override
  void paint(Canvas canvas, Size size) {
    canvas.save();
    canvas.scale(size.width / 24, size.height / 24);
    final blue = Path()
      ..moveTo(21.6, 12.23)
      ..cubicTo(21.6, 11.52, 21.54, 10.84, 21.42, 10.18)
      ..lineTo(12, 10.18)
      ..lineTo(12, 14.05)
      ..lineTo(17.38, 14.05)
      ..cubicTo(17.15, 15.3, 16.44, 16.36, 15.38, 17.07)
      ..lineTo(15.38, 19.58)
      ..lineTo(18.62, 19.58)
      ..cubicTo(20.51, 17.84, 21.6, 15.27, 21.6, 12.23)
      ..close();
    final green = Path()
      ..moveTo(12, 22)
      ..cubicTo(14.7, 22, 16.96, 21.1, 18.62, 19.58)
      ..lineTo(15.38, 17.07)
      ..cubicTo(14.48, 17.67, 13.33, 18.02, 12, 18.02)
      ..cubicTo(9.4, 18.02, 7.2, 16.26, 6.41, 13.9)
      ..lineTo(3.07, 13.9)
      ..lineTo(3.07, 16.49)
      ..cubicTo(4.72, 19.76, 8.1, 22, 12, 22)
      ..close();
    final yellow = Path()
      ..moveTo(6.41, 13.9)
      ..cubicTo(6.21, 13.3, 6.09, 12.66, 6.09, 12)
      ..cubicTo(6.09, 11.34, 6.21, 10.7, 6.41, 10.1)
      ..lineTo(6.41, 7.51)
      ..lineTo(3.07, 7.51)
      ..cubicTo(2.39, 8.86, 2, 10.38, 2, 12)
      ..cubicTo(2, 13.62, 2.39, 15.14, 3.07, 16.49)
      ..close();
    final red = Path()
      ..moveTo(12, 5.98)
      ..cubicTo(13.47, 5.98, 14.79, 6.49, 15.82, 7.49)
      ..lineTo(18.69, 4.62)
      ..cubicTo(16.96, 3, 14.7, 2, 12, 2)
      ..cubicTo(8.1, 2, 4.72, 4.24, 3.07, 7.51)
      ..lineTo(6.41, 10.1)
      ..cubicTo(7.2, 7.74, 9.4, 5.98, 12, 5.98)
      ..close();
    canvas.drawPath(blue, Paint()..color = const Color(0xFF4285F4));
    canvas.drawPath(green, Paint()..color = const Color(0xFF34A853));
    canvas.drawPath(yellow, Paint()..color = const Color(0xFFFBBC05));
    canvas.drawPath(red, Paint()..color = const Color(0xFFEA4335));
    canvas.restore();
  }

  @override
  bool shouldRepaint(_GoogleLogoPainter oldDelegate) => false;
}
