import 'package:flutter/material.dart';

/// 재시도로 복구할 수 없는 앱 설정 오류를 표시합니다.
class AppConfigurationFailureScreen extends StatelessWidget {
  const AppConfigurationFailureScreen({required this.message, super.key});

  /// 사용자에게 표시할 앱 설정 오류 메시지
  final String message;

  @override
  Widget build(BuildContext context) {
    return Scaffold(body: Center(child: Text(message)));
  }
}
