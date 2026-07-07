import 'package:flutter/material.dart';

import '../app/app_constants.dart';
import '../models/recommendation_option.dart';

/// 검색 필터에서 사용하는 선택형 리스트 박스입니다.
class SearchOptionDropdown extends StatefulWidget {
  /// 선택 옵션과 선택 상태를 받는 리스트 박스를 만듭니다.
  const SearchOptionDropdown({
    required this.label,
    required this.options,
    required this.selectedCodes,
    required this.closeOnSelect,
    required this.onSelected,
    super.key,
  });

  /// 필터 항목 라벨입니다.
  final String label;

  /// 선택 가능한 옵션 목록입니다.
  final List<RecommendationOption> options;

  /// 현재 선택된 옵션 코드 목록입니다.
  final Set<String> selectedCodes;

  /// 옵션 선택 후 리스트 박스를 닫을지 여부입니다.
  final bool closeOnSelect;

  /// 옵션을 선택했을 때 호출됩니다.
  final ValueChanged<String> onSelected;

  @override
  State<SearchOptionDropdown> createState() => _SearchOptionDropdownState();
}

class _SearchOptionDropdownState extends State<SearchOptionDropdown> {
  static const _optionBackground = Color(0xFFFFF7F4);
  final ScrollController _scrollController = ScrollController();
  bool _isOpen = false;

  @override
  void dispose() {
    _scrollController.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    if (widget.options.isEmpty) {
      return const SizedBox.shrink();
    }
    return TapRegion(
      onTapOutside: (_) {
        if (_isOpen) {
          setState(() {
            _isOpen = false;
          });
        }
      },
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            widget.label,
            style: const TextStyle(
              color: AppColors.muted,
              fontWeight: FontWeight.w800,
            ),
          ),
          const SizedBox(height: 8),
          InkWell(
            borderRadius: BorderRadius.circular(8),
            onTap: () {
              setState(() {
                _isOpen = !_isOpen;
              });
            },
            child: Container(
              width: double.infinity,
              padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 14),
              decoration: BoxDecoration(
                color: _optionBackground,
                border: Border.all(
                  color: _isOpen ? AppColors.accent : AppColors.border,
                  width: _isOpen ? 1.4 : 1,
                ),
                borderRadius: BorderRadius.circular(8),
              ),
              child: Row(
                children: [
                  Expanded(
                    child: Text(
                      _fieldText(),
                      overflow: TextOverflow.ellipsis,
                      style: const TextStyle(
                        color: AppColors.ink,
                        fontSize: 16,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                  ),
                  Icon(
                    _isOpen
                        ? Icons.keyboard_arrow_up_rounded
                        : Icons.keyboard_arrow_down_rounded,
                    color: AppColors.muted,
                  ),
                ],
              ),
            ),
          ),
          if (_isOpen) ...[
            const SizedBox(height: 4),
            Container(
              width: double.infinity,
              constraints: const BoxConstraints(maxHeight: 220),
              decoration: BoxDecoration(
                color: _optionBackground,
                border: Border.all(color: AppColors.border),
                borderRadius: BorderRadius.circular(8),
                boxShadow: const [
                  BoxShadow(
                    color: Color(0x1F000000),
                    blurRadius: 16,
                    offset: Offset(0, 8),
                  ),
                ],
              ),
              clipBehavior: Clip.antiAlias,
              child: Scrollbar(
                controller: _scrollController,
                thumbVisibility: true,
                child: ListView.separated(
                  controller: _scrollController,
                  padding: EdgeInsets.zero,
                  shrinkWrap: true,
                  primary: false,
                  itemCount: widget.options.length,
                  separatorBuilder: (_, _) =>
                      const Divider(height: 1, color: AppColors.divider),
                  itemBuilder: (context, index) {
                    final option = widget.options[index];
                    final isSelected = widget.selectedCodes.contains(
                      option.code,
                    );
                    return InkWell(
                      onTap: () {
                        widget.onSelected(option.code);
                        if (widget.closeOnSelect) {
                          setState(() {
                            _isOpen = false;
                          });
                        }
                      },
                      child: Container(
                        color: _optionBackground,
                        padding: const EdgeInsets.symmetric(
                          horizontal: 14,
                          vertical: 16,
                        ),
                        child: Row(
                          children: [
                            Expanded(
                              child: Text(
                                option.name,
                                overflow: TextOverflow.ellipsis,
                                style: const TextStyle(
                                  color: AppColors.ink,
                                  fontSize: 16,
                                  fontWeight: FontWeight.w700,
                                ),
                              ),
                            ),
                            if (isSelected)
                              const Icon(
                                Icons.check_rounded,
                                color: AppColors.accent,
                              ),
                          ],
                        ),
                      ),
                    );
                  },
                ),
              ),
            ),
          ],
        ],
      ),
    );
  }

  String _fieldText() {
    final selectedOptions = widget.options
        .where((option) => widget.selectedCodes.contains(option.code))
        .toList();
    if (selectedOptions.isEmpty) {
      return '${widget.label} 선택';
    }
    if (selectedOptions.length == 1) {
      return selectedOptions.single.name;
    }
    return '${selectedOptions.length}개 선택됨';
  }
}

/// 검색 필터에서 선택된 옵션을 표시하는 칩 목록입니다.
class SearchOptionChips extends StatelessWidget {
  /// 선택된 옵션과 삭제 동작을 받는 칩 목록을 만듭니다.
  const SearchOptionChips({
    required this.options,
    required this.onDeleted,
    super.key,
  });

  /// 선택된 옵션 목록입니다.
  final List<RecommendationOption> options;

  /// 선택 해제 버튼을 눌렀을 때 호출됩니다.
  final ValueChanged<String> onDeleted;

  @override
  Widget build(BuildContext context) {
    return Wrap(
      spacing: 8,
      runSpacing: 8,
      children: options.map((option) {
        return InputChip(
          label: Text(option.name),
          onDeleted: () => onDeleted(option.code),
          deleteIcon: const Icon(Icons.close_rounded, size: 18),
          backgroundColor: AppColors.background,
          side: const BorderSide(color: AppColors.border),
          labelStyle: const TextStyle(
            color: AppColors.ink,
            fontWeight: FontWeight.w800,
          ),
        );
      }).toList(),
    );
  }
}
