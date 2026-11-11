import 'package:flutter/material.dart';
import 'package:url_launcher/url_launcher.dart';

import '../services/app_update_service.dart';

/// 선택 업데이트 안내 또는 닫을 수 없는 필수 업데이트 화면
class AppUpdatePrompt extends StatefulWidget {
  /// [update]가 필수면 스토어 이동 후에도 유지하고 선택이면 [onLater]로 종료
  const AppUpdatePrompt({
    required this.update,
    this.onLater,
    this.onRetry,
    this.openStore,
    super.key,
  });

  /// 서버 정책으로 판정한 업데이트 정보
  final AppUpdate update;

  /// 선택 업데이트 보류 또는 스토어 이동 성공 시 콜백
  final VoidCallback? onLater;

  /// 필수 업데이트 화면에서 정책을 다시 확인하는 콜백
  final VoidCallback? onRetry;

  /// 미지정 시 외부 앱으로 스토어를 여는 함수
  final Future<bool> Function(Uri)? openStore;

  @override
  State<AppUpdatePrompt> createState() => _AppUpdatePromptState();
}

class _AppUpdatePromptState extends State<AppUpdatePrompt> {
  bool _opening = false;
  bool _failed = false;

  Future<void> _openStore() async {
    setState(() {
      _opening = true;
      _failed = false;
    });
    var opened = false;
    try {
      opened =
          await (widget.openStore?.call(widget.update.storeUrl) ??
              launchUrl(
                widget.update.storeUrl,
                mode: LaunchMode.externalApplication,
              ));
    } catch (_) {
      // 스토어 부재 또는 플랫폼 실행 실패 시 같은 안내에서 재시도
    }
    if (!mounted) return;
    setState(() {
      _opening = false;
      _failed = !opened;
    });
    if (opened && !widget.update.isRequired) widget.onLater?.call();
  }

  @override
  Widget build(BuildContext context) {
    final required = widget.update.isRequired;
    final content = Text(
      _failed
          ? '스토어를 열 수 없습니다. 잠시 후 다시 시도해 주세요.'
          : required
          ? '안정적인 서비스 이용을 위해 최신 버전 ${widget.update.version}으로 업데이트해 주세요.'
          : '최신 버전 ${widget.update.version}으로 업데이트하고 새로운 기능과 개선 사항을 만나보세요.',
    );
    final actions = <Widget>[
      if (!required)
        TextButton(
          onPressed: _opening ? null : widget.onLater,
          child: const Text('나중에'),
        ),
      FilledButton(
        onPressed: _opening ? null : _openStore,
        child: Text(_opening ? '스토어 여는 중…' : '업데이트'),
      ),
      if (required)
        TextButton(
          onPressed: _opening ? null : widget.onRetry,
          child: const Text('업데이트 확인'),
        ),
    ];
    return PopScope(
      canPop: false,
      child: required
          ? Scaffold(
              body: SafeArea(
                child: Center(
                  child: Padding(
                    padding: const EdgeInsets.all(24),
                    child: Column(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        Text(
                          '업데이트가 필요해요',
                          style: Theme.of(context).textTheme.headlineSmall,
                        ),
                        const SizedBox(height: 16),
                        content,
                        const SizedBox(height: 24),
                        ...actions,
                      ],
                    ),
                  ),
                ),
              ),
            )
          : Scaffold(
              backgroundColor: Colors.black54,
              body: Center(
                child: AlertDialog(
                  title: const Text('새 버전이 있어요'),
                  content: content,
                  actions: actions,
                ),
              ),
            ),
    );
  }
}
