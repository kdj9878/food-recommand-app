import 'package:flutter/material.dart';

class SessionRestoreFailureScreen extends StatefulWidget {
  const SessionRestoreFailureScreen({
    required this.message,
    required this.onRetry,
    super.key,
  });

  final String message;
  final Future<void> Function() onRetry;

  @override
  State<SessionRestoreFailureScreen> createState() =>
      _SessionRestoreFailureScreenState();
}

class _SessionRestoreFailureScreenState
    extends State<SessionRestoreFailureScreen> {
  bool _retrying = false;
  String? _retryError;

  Future<void> _retry() async {
    if (_retrying) return;
    setState(() {
      _retrying = true;
      _retryError = null;
    });
    try {
      await widget.onRetry();
    } on Object {
      if (mounted) setState(() => _retryError = '다시 시도하지 못했습니다.');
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
            if (_retryError != null) ...[
              const SizedBox(height: 8),
              Text(_retryError!),
            ],
            const SizedBox(height: 12),
            FilledButton(
              onPressed: _retrying ? null : _retry,
              child: Text(_retrying ? '복원 중...' : '다시 시도'),
            ),
          ],
        ),
      ),
    );
  }
}
