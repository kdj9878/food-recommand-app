import 'package:flutter/material.dart';

import '../models/sort_option.dart';

/// 목록의 정렬 기준을 선택하는 가로 선택 컨트롤입니다.
class SortOptionSelector extends StatelessWidget {
  /// 현재 선택된 정렬 기준과 변경 콜백을 받는 선택 컨트롤을 만듭니다.
  const SortOptionSelector({
    required this.selectedOption,
    required this.onChanged,
    super.key,
  });

  /// 현재 선택된 정렬 기준입니다.
  final SortOption selectedOption;

  /// 정렬 기준을 눌렀을 때 실행할 동작입니다.
  final ValueChanged<SortOption> onChanged;

  @override
  Widget build(BuildContext context) {
    return SizedBox(
      height: 38,
      child: ListView.separated(
        scrollDirection: Axis.horizontal,
        itemCount: SortOption.values.length,
        separatorBuilder: (_, _) => const SizedBox(width: 8),
        itemBuilder: (context, index) {
          final option = SortOption.values[index];
          final isSelected = selectedOption == option;

          return ChoiceChip(
            label: Text(option.label),
            selected: isSelected,
            onSelected: (_) => onChanged(option),
            showCheckmark: false,
            selectedColor: const Color(0xFF211F1B),
            backgroundColor: Colors.white,
            side: BorderSide(
              color: isSelected
                  ? const Color(0xFF211F1B)
                  : const Color(0xFFE3DCD1),
            ),
            labelStyle: TextStyle(
              color: isSelected ? Colors.white : const Color(0xFF70675D),
              fontSize: 13,
              fontWeight: FontWeight.w900,
            ),
            shape: RoundedRectangleBorder(
              borderRadius: BorderRadius.circular(999),
            ),
          );
        },
      ),
    );
  }
}
