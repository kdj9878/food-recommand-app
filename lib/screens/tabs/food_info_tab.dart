import 'package:flutter/material.dart';

import '../../models/food_item.dart';

/// 음식 이름, 설명, 태그를 보여주는 탭 콘텐츠입니다.
class FoodInfoTab extends StatelessWidget {
  /// [food]의 기본 정보 탭을 만듭니다.
  const FoodInfoTab({required this.food, super.key});

  /// 이름, 설명, 태그를 표시할 음식 정보입니다.
  final FoodItem food;

  @override
  Widget build(BuildContext context) {
    return ListView(
      padding: const EdgeInsets.only(top: 4, bottom: 28),
      children: [
        Text(
          food.name,
          style: const TextStyle(
            fontSize: 34,
            height: 1.06,
            fontWeight: FontWeight.w900,
          ),
        ),
        const SizedBox(height: 10),
        Text(
          food.description,
          style: const TextStyle(
            color: Color(0xFF514940),
            fontSize: 16,
            height: 1.68,
            fontWeight: FontWeight.w500,
          ),
        ),
        const SizedBox(height: 20),
        Wrap(
          spacing: 8,
          runSpacing: 8,
          children: [
            for (final tag in food.tags)
              Chip(
                label: Text(tag),
                backgroundColor: const Color(0xFFE8F0E4),
                side: BorderSide.none,
                labelStyle: const TextStyle(
                  color: Color(0xFF38664F),
                  fontWeight: FontWeight.w800,
                ),
              ),
          ],
        ),
      ],
    );
  }
}
