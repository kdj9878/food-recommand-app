import '../l10n/l10n.dart';

import 'package:flutter/material.dart';

/// 로그인 세션 복원 실패 메시지와 재시도 동작을 제공하는 화면
class SessionRestoreFailureScreen extends StatefulWidget {
  /// [message]와 비동기 [onRetry] 동작을 제공하는 복원 실패 화면 생성
  const SessionRestoreFailureScreen({
    required this.message,
    required this.onRetry,
    super.key,
  });

  /// 사용자에게 표시할 세션 복원 실패 메시지
  final String message;

  /// 세션 복원을 다시 시도하는 비동기 콜백
  final Future<void> Function() onRetry;

  @override
  State<SessionRestoreFailureScreen> createState() =>
      _SessionRestoreFailureScreenState();
}

class _SessionRestoreFailureScreenState
    extends State<SessionRestoreFailureScreen> {
  bool _retrying = false;

  Future<void> _retry() async {
    if (_retrying) return;
    setState(() {
      _retrying = true;
    });
    try {
      await widget.onRetry();
    } finally {
      if (mounted) setState(() => _retrying = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      body: Center(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Text(widget.message),
            const SizedBox(height: 12),
            FilledButton(
              onPressed: _retrying ? null : _retry,
              child: Text(
                _retrying ? context.l10n.restoring : context.l10n.retry,
              ),
            ),
          ],
        ),
      ),
    );
  }
}
