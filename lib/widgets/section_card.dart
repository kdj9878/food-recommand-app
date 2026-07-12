import 'package:flutter/material.dart';

import '../app/app_constants.dart';

/// 설정 화면과 입력 화면에서 제목과 콘텐츠를 담는 공통 섹션 카드입니다.
class SectionCard extends StatelessWidget {
  /// 선택적인 제목/보조 설명과 본문 위젯을 가진 섹션 카드를 만듭니다.
  const SectionCard({
    required this.child,
    this.title,
    this.subtitle,
    super.key,
  });

  /// 섹션 상단 제목입니다.
  final String? title;

  /// 제목 옆에 표시할 보조 설명입니다.
  final String? subtitle;

  /// 섹션 본문입니다.
  final Widget child;

  @override
  Widget build(BuildContext context) {
    return Material(
      color: Colors.white,
      shape: RoundedRectangleBorder(
        side: const BorderSide(color: AppColors.border),
        borderRadius: BorderRadius.circular(8),
      ),
      clipBehavior: Clip.antiAlias,
      child: Padding(
        padding: const EdgeInsets.all(14),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            if (title != null) ...[
              Row(
                children: [
                  Text(
                    title!,
                    style: const TextStyle(
                      fontSize: 16,
                      fontWeight: FontWeight.w900,
                    ),
                  ),
                  if (subtitle != null) ...[
                    const SizedBox(width: 8),
                    Text(
                      subtitle!,
                      style: const TextStyle(
                        color: AppColors.muted,
                        fontSize: 12,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                  ],
                ],
              ),
              const SizedBox(height: 12),
            ],
            child,
          ],
        ),
      ),
    );
  }
}
