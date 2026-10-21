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
    return const Text(
      'G',
      style: TextStyle(
        color: Color(0xFF4285F4),
        fontSize: 18,
        fontWeight: FontWeight.w900,
      ),
    );
  }
}
