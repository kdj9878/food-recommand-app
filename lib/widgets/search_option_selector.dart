import '../l10n/l10n.dart';

import 'package:flutter/material.dart';

import '../app/app_constants.dart';
import '../models/recommendation_option.dart';

/// 현재 선택값을 표시하고 검색 필터 선택 창을 여는 필드
class SearchOptionSelector extends StatelessWidget {
  /// 선택 옵션과 현재 선택 상태, 선택 창 열기 동작을 받는 필드 생성
  const SearchOptionSelector({
    required this.label,
    required this.options,
    required this.selectedCodes,
    required this.onPressed,
    super.key,
  });

  /// 필터 항목 이름
  final String label;

  /// 선택 가능한 옵션
  final List<RecommendationOption> options;

  /// 현재 선택된 옵션 코드
  final Set<String> selectedCodes;

  /// 선택 창을 여는 콜백
  final VoidCallback onPressed;

  @override
  Widget build(BuildContext context) {
    if (options.isEmpty) return const SizedBox.shrink();
    final selected = options
        .where((option) => selectedCodes.contains(option.code))
        .toList();
    final text = selected.isEmpty
        ? context.l10n.selectLabel((label).toString())
        : selected.length == 1
        ? selected.single.name
        : context.l10n.selectedCount((selected.length).toString());
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(
          label,
          style: const TextStyle(
            color: AppColors.muted,
            fontWeight: FontWeight.w800,
          ),
        ),
        const SizedBox(height: 8),
        Semantics(
          button: true,
          label: context.l10n.selectLabel((label).toString()),
          child: InkWell(
            key: ValueKey('searchOption-$label'),
            onTap: onPressed,
            borderRadius: BorderRadius.circular(8),
            child: Container(
              width: double.infinity,
              padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 14),
              decoration: BoxDecoration(
                color: const Color(0xFFFFF7F4),
                border: Border.all(color: AppColors.border),
                borderRadius: BorderRadius.circular(8),
              ),
              child: Row(
                children: [
                  Expanded(
                    child: Text(
                      text,
                      overflow: TextOverflow.ellipsis,
                      style: const TextStyle(
                        color: AppColors.ink,
                        fontSize: 16,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                  ),
                  const Icon(
                    Icons.keyboard_arrow_down_rounded,
                    color: AppColors.muted,
                  ),
                ],
              ),
            ),
          ),
        ),
      ],
    );
  }
}

/// 검색 필터에서 선택된 옵션을 표시하는 칩 목록.
class SearchOptionChips extends StatelessWidget {
  /// 선택된 옵션과 삭제 동작을 받는 칩 목록을 생성
  const SearchOptionChips({
    required this.options,
    required this.onDeleted,
    super.key,
  });

  /// 선택된 옵션 목록.
  final List<RecommendationOption> options;

  /// 선택 해제 버튼을 눌렀을 때 호출.
  final ValueChanged<String> onDeleted;

  @override
  Widget build(BuildContext context) => Wrap(
    spacing: 8,
    runSpacing: 8,
    children: options
        .map(
          (option) => InputChip(
            label: Text(option.name),
            onDeleted: () => onDeleted(option.code),
            deleteIcon: const Icon(Icons.close_rounded, size: 18),
            backgroundColor: AppColors.background,
            side: const BorderSide(color: AppColors.border),
            labelStyle: const TextStyle(
              color: AppColors.ink,
              fontWeight: FontWeight.w800,
            ),
          ),
        )
        .toList(),
  );
}
