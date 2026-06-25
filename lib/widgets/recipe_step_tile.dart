import 'package:flutter/material.dart';

import '../app/app_constants.dart';

/// 번호가 붙은 레시피 조리 단계를 표시하는 행 위젯입니다.
class RecipeStepTile extends StatelessWidget {
  /// 단계 번호 [number]와 조리 설명 [text]를 가진 타일을 만듭니다.
  const RecipeStepTile({required this.number, required this.text, super.key});

  /// 원형 배지에 표시할 1부터 시작하는 단계 번호입니다.
  final int number;

  /// 해당 단계의 조리 설명입니다.
  final String text;

  @override
  Widget build(BuildContext context) {
    return Container(
      margin: const EdgeInsets.only(bottom: 10),
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(
        color: Colors.white,
        border: Border.all(color: AppColors.border),
        borderRadius: BorderRadius.circular(8),
      ),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          CircleAvatar(
            radius: 14,
            backgroundColor: AppColors.accent,
            child: Text(
              '$number',
              style: const TextStyle(
                color: Colors.white,
                fontSize: 12,
                fontWeight: FontWeight.w900,
              ),
            ),
          ),
          const SizedBox(width: 12),
          Expanded(
            child: Text(
              text,
              style: const TextStyle(
                color: Color(0xFF514940),
                fontSize: 15,
                height: 1.55,
                fontWeight: FontWeight.w600,
              ),
            ),
          ),
        ],
      ),
    );
  }
}
