import 'package:flutter/material.dart';

/// 중앙 카드를 강조하고 양옆 카드를 미리 보여주는 수평 캐러셀
///
/// 카드 간 거리의 25% 이상 이동하거나 빠르게 밀면 해당 방향으로 전환하고,
/// 짧은 드래그와 취소는 현재 페이지로 복귀. 전환 애니메이션 완료 후에만
/// 이동 콜백을 실행하며 완료 전까지 추가 입력을 무시
class HorizontalSwipePager extends StatefulWidget {
  /// 현재·인접 페이지와 전환 완료 콜백을 사용하는 스와이프 영역 생성
  const HorizontalSwipePager({
    required this.current,
    required this.previous,
    required this.next,
    required this.onPrevious,
    required this.onNext,
    required this.onTap,
    this.beforePrevious,
    this.afterNext,
    super.key,
  });

  /// 정지 상태에서 표시할 현재 페이지
  final Widget current;

  /// 왼쪽 가장자리에서 일부 노출되는 이전 카드
  final Widget previous;

  /// 오른쪽 가장자리에서 일부 노출되는 다음 카드
  final Widget next;

  /// 이전 카드가 중앙으로 이동할 때 왼편에서 이어질 두 칸 전 미리보기
  final Widget? beforePrevious;

  /// 다음 카드가 중앙으로 이동할 때 오른편에서 이어질 두 칸 뒤 미리보기
  final Widget? afterNext;

  /// 이전 페이지로 이동하는 애니메이션이 완료되었을 때 실행할 콜백
  final VoidCallback onPrevious;

  /// 다음 페이지로 이동하는 애니메이션이 완료되었을 때 실행할 콜백
  final VoidCallback onNext;

  /// 드래그 없이 중앙 카드를 눌렀을 때 실행할 콜백
  final VoidCallback onTap;

  @override
  State<HorizontalSwipePager> createState() => _HorizontalSwipePagerState();
}

class _HorizontalSwipePagerState extends State<HorizontalSwipePager>
    with SingleTickerProviderStateMixin {
  late final AnimationController _offset = AnimationController.unbounded(
    vsync: this,
  );
  bool _isSettling = false;
  bool _pointerCanceled = false;

  @override
  void dispose() {
    _offset.dispose();
    super.dispose();
  }

  /// 드래그 거리와 놓는 순간의 속도로 목적지를 정하고 이동 완료 후 콜백 실행
  Future<void> _settle(
    double width,
    double velocity, {
    bool cancel = false,
  }) async {
    if (_isSettling || (cancel && _offset.value == 0)) return;
    final double target;
    if (cancel) {
      target = 0;
    } else if (velocity.abs() >= 500) {
      target = velocity < 0 ? -width : width;
    } else if (_offset.value.abs() >= width * 0.25) {
      target = _offset.value < 0 ? -width : width;
    } else {
      target = 0;
    }
    setState(() => _isSettling = true);
    try {
      await _offset
          .animateTo(
            target,
            duration: const Duration(milliseconds: 240),
            curve: Curves.easeOutCubic,
          )
          .orCancel;
    } on TickerCanceled {
      // 화면이 닫힌 뒤 이동 콜백 실행 방지
      return;
    }
    if (!mounted) return;
    setState(() {
      _isSettling = false;
      _offset.value = 0;
    });
    if (target < 0) {
      widget.onNext();
    } else if (target > 0) {
      widget.onPrevious();
    }
  }

  @override
  Widget build(BuildContext context) {
    return LayoutBuilder(
      builder: (context, constraints) {
        final width = constraints.maxWidth;
        const sideScale = 0.9;
        final cardWidth = width * 0.88;
        // 사진 미리보기 폭을 제한해 양옆 카드의 텍스트 여백 보호
        final previewWidth = (width * 0.035).clamp(0.0, 12.0);
        final pageDistance = (width + cardWidth * sideScale) / 2 - previewWidth;
        return AbsorbPointer(
          absorbing: _isSettling,
          child: GestureDetector(
            behavior: HitTestBehavior.opaque,
            onTapUp: (details) {
              final x = details.localPosition.dx;
              if (x < (width - cardWidth) / 2) {
                _settle(pageDistance, 500);
              } else if (x > (width + cardWidth) / 2) {
                _settle(pageDistance, -500);
              } else {
                widget.onTap();
              }
            },
            onHorizontalDragUpdate: (details) {
              _offset.value = (_offset.value + details.delta.dx).clamp(
                -pageDistance,
                pageDistance,
              );
            },
            onHorizontalDragEnd: (details) => _settle(
              pageDistance,
              details.primaryVelocity ?? 0,
              cancel: _pointerCanceled,
            ),
            onHorizontalDragCancel: () =>
                _settle(pageDistance, 0, cancel: true),
            child: Listener(
              onPointerDown: (_) => _pointerCanceled = false,
              onPointerCancel: (_) => _pointerCanceled = true,
              child: ClipRect(
                child: AnimatedBuilder(
                  animation: _offset,
                  builder: (context, child) {
                    final offset = _offset.value;
                    Widget card(Widget content, int page) {
                      final x = page * pageDistance + offset;
                      final distance = (x / pageDistance).abs().clamp(0.0, 1.0);
                      return Positioned(
                        left: (width - cardWidth) / 2 + x,
                        top: 0,
                        bottom: 0,
                        width: cardWidth,
                        child: Transform.scale(
                          scale: 1 - distance * (1 - sideScale),
                          child: ExcludeSemantics(
                            excluding: page != 0,
                            child: IgnorePointer(
                              ignoring: page != 0,
                              child: RepaintBoundary(child: content),
                            ),
                          ),
                        ),
                      );
                    }

                    return Stack(
                      fit: StackFit.expand,
                      children: [
                        if (widget.beforePrevious case final preview?)
                          card(preview, -2),
                        card(widget.previous, -1),
                        card(widget.current, 0),
                        card(widget.next, 1),
                        if (widget.afterNext case final preview?)
                          card(preview, 2),
                      ],
                    );
                  },
                ),
              ),
            ),
          ),
        );
      },
    );
  }
}
