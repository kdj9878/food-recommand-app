import 'package:flutter/material.dart';

import '../models/food_item.dart';
import 'network_image_view.dart';

/// 추천 음식 이미지와 요약 정보를 크게 보여주는 카드입니다.
class FoodHeroCard extends StatelessWidget {
  /// [food] 정보를 표시하는 추천 카드를 만듭니다.
  const FoodHeroCard({required this.food, required this.swipeHint, super.key});

  /// 이 카드에 표시할 음식 정보입니다.
  final FoodItem food;

  /// 카드 오른쪽 상단에 표시할 스와이프 안내 문구입니다.
  final String swipeHint;

  @override
  Widget build(BuildContext context) {
    return ClipRRect(
      borderRadius: BorderRadius.circular(28),
      child: Stack(
        fit: StackFit.expand,
        children: [
          NetworkImageView(
            url: food.imageUrl,
            semanticLabel: food.name,
            fit: BoxFit.fitWidth,
          ),
          const DecoratedBox(
            decoration: BoxDecoration(
              gradient: LinearGradient(
                begin: Alignment.topCenter,
                end: Alignment.bottomCenter,
                colors: [
                  Colors.transparent,
                  Color(0x22000000),
                  Color(0xDD000000),
                ],
                stops: [0.1, 0.48, 1],
              ),
            ),
          ),
          Positioned(
            top: 18,
            right: 18,
            child: DecoratedBox(
              decoration: BoxDecoration(
                color: const Color(0x66000000),
                borderRadius: BorderRadius.circular(999),
              ),
              child: Padding(
                padding: const EdgeInsets.symmetric(
                  horizontal: 12,
                  vertical: 8,
                ),
                child: Text(
                  swipeHint,
                  style: const TextStyle(
                    color: Colors.white,
                    fontSize: 12,
                    fontWeight: FontWeight.w800,
                  ),
                ),
              ),
            ),
          ),
          Positioned(
            left: 22,
            right: 22,
            bottom: 24,
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              mainAxisSize: MainAxisSize.min,
              children: [
                Text(
                  food.category,
                  style: const TextStyle(
                    color: Color(0xFFFFCFB8),
                    fontWeight: FontWeight.w900,
                  ),
                ),
                const SizedBox(height: 8),
                Text(
                  food.name,
                  style: const TextStyle(
                    color: Colors.white,
                    fontSize: 52,
                    height: 0.96,
                    fontWeight: FontWeight.w900,
                  ),
                ),
                const SizedBox(height: 12),
                Text(
                  food.shortDescription,
                  style: const TextStyle(
                    color: Color(0xFFEFE8DE),
                    fontSize: 16,
                    height: 1.45,
                    fontWeight: FontWeight.w600,
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}
