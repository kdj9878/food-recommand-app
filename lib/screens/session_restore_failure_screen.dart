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
              child: Text(_retrying ? '복원 중...' : '다시 시도'),
            ),
          ],
        ),
      ),
    );
  }
}
