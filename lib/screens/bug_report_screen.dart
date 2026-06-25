import 'package:flutter/material.dart';

import '../app/app_constants.dart';
import '../widgets/section_card.dart';

/// 앱 사용 중 발견한 문제를 입력해 제출하는 버그 리포트 화면입니다.
class BugReportScreen extends StatefulWidget {
  /// 버그 리포트 화면을 만듭니다.
  const BugReportScreen({super.key});

  @override
  State<BugReportScreen> createState() => _BugReportScreenState();
}

class _BugReportScreenState extends State<BugReportScreen> {
  static const _thankYouDuration = Duration(seconds: 1);

  final _formKey = GlobalKey<FormState>();
  final _deviceController = TextEditingController();
  final _occurredAtController = TextEditingController();
  final _issueController = TextEditingController();
  final _reproductionController = TextEditingController();

  @override
  void dispose() {
    _deviceController.dispose();
    _occurredAtController.dispose();
    _issueController.dispose();
    _reproductionController.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: AppColors.background,
      appBar: AppBar(
        backgroundColor: AppColors.background,
        elevation: 0,
        title: const Text(
          '버그 리포트',
          style: TextStyle(fontWeight: FontWeight.w900),
        ),
      ),
      body: Form(
        key: _formKey,
        child: ListView(
          padding: const EdgeInsets.fromLTRB(18, 8, 18, 28),
          children: [
            SectionCard(
              title: '기종',
              child: TextFormField(
                key: const ValueKey('bugReportDeviceField'),
                controller: _deviceController,
                decoration: const InputDecoration(
                  hintText: '예: iPhone 16e, Galaxy S25',
                  border: OutlineInputBorder(),
                ),
                validator: _requiredValidator,
              ),
            ),
            const SizedBox(height: 14),
            SectionCard(
              title: '이슈 발생 일시',
              child: TextFormField(
                key: const ValueKey('bugReportOccurredAtField'),
                controller: _occurredAtController,
                decoration: const InputDecoration(
                  hintText: '예: 2026-06-25 14:30',
                  border: OutlineInputBorder(),
                ),
                validator: _requiredValidator,
              ),
            ),
            const SizedBox(height: 14),
            SectionCard(
              title: '이슈 내용',
              child: TextFormField(
                key: const ValueKey('bugReportIssueField'),
                controller: _issueController,
                minLines: 4,
                maxLines: 6,
                decoration: const InputDecoration(
                  hintText: '발생한 문제를 입력해 주세요',
                  border: OutlineInputBorder(),
                ),
                validator: _requiredValidator,
              ),
            ),
            const SizedBox(height: 14),
            SectionCard(
              title: '재현 방법',
              child: TextFormField(
                key: const ValueKey('bugReportReproductionField'),
                controller: _reproductionController,
                minLines: 4,
                maxLines: 6,
                decoration: const InputDecoration(
                  hintText: '문제를 다시 발생시키는 순서를 입력해 주세요',
                  border: OutlineInputBorder(),
                ),
                validator: _requiredValidator,
              ),
            ),
            const SizedBox(height: 22),
            FilledButton(
              onPressed: _submitBugReport,
              style: FilledButton.styleFrom(
                backgroundColor: AppColors.ink,
                foregroundColor: Colors.white,
                padding: const EdgeInsets.symmetric(vertical: 15),
                shape: RoundedRectangleBorder(
                  borderRadius: BorderRadius.circular(8),
                ),
              ),
              child: const Text(
                '제출',
                style: TextStyle(fontWeight: FontWeight.w900),
              ),
            ),
          ],
        ),
      ),
    );
  }

  /// 필수 입력 값을 검증합니다.
  String? _requiredValidator(String? value) {
    if (value == null || value.trim().isEmpty) {
      return '필수 입력입니다.';
    }
    return null;
  }

  /// 제출 완료 안내 모달을 잠시 표시한 뒤 초기 화면으로 돌아갑니다.
  Future<void> _submitBugReport() async {
    if (!_formKey.currentState!.validate()) {
      return;
    }

    final navigator = Navigator.of(context);
    showDialog<void>(
      context: context,
      barrierDismissible: false,
      builder: (context) => const _BugReportThankYouDialog(),
    );

    await Future<void>.delayed(_thankYouDuration);

    if (!mounted) {
      return;
    }

    navigator
      ..pop()
      ..popUntil((route) => route.isFirst);
  }
}

class _BugReportThankYouDialog extends StatelessWidget {
  const _BugReportThankYouDialog();

  @override
  Widget build(BuildContext context) {
    return const AlertDialog(
      content: Padding(
        padding: EdgeInsets.symmetric(vertical: 12),
        child: Text(
          '소중한 제보 감사합니다. 🙇',
          textAlign: TextAlign.center,
          style: TextStyle(
            color: AppColors.ink,
            fontSize: 22,
            height: 1.35,
            fontWeight: FontWeight.w900,
          ),
        ),
      ),
    );
  }
}
