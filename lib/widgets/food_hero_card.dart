import '../l10n/l10n.dart';

import 'package:flutter/material.dart';

import '../app/app_constants.dart';
import '../models/food_item.dart';
import 'network_image_view.dart';

/// 추천 음식 이미지와 요약 정보를 크게 보여주는 카드.
class FoodHeroCard extends StatelessWidget {
  /// [food] 정보를 표시하는 추천 카드를 생성
  const FoodHeroCard({required this.food, super.key});

  /// 이 카드에 표시할 음식 정보.
  final FoodItem food;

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
            fit: BoxFit.cover,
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
            left: 22,
            right: 22,
            bottom: 24,
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              mainAxisSize: MainAxisSize.min,
              children: [
                Text(
                  food.cuisineType,
                  style: const TextStyle(
                    color: Color(0xFFFFCFB8),
                    fontWeight: FontWeight.w900,
                  ),
                ),
                const SizedBox(height: 8),
                _HighlightedFoodName(name: food.name),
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
                const SizedBox(height: 14),
                Text(
                  context.l10n.tapImageHint,
                  style: TextStyle(
                    color: Color(0xFFD9D3C9),
                    fontSize: 13,
                    fontWeight: FontWeight.w700,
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

class _HighlightedFoodName extends StatelessWidget {
  const _HighlightedFoodName({required this.name});

  final String name;

  @override
  Widget build(BuildContext context) {
    return Stack(
      clipBehavior: Clip.none,
      children: [
        Positioned(
          left: -3,
          right: -3,
          bottom: 2,
          height: 20,
          child: DecoratedBox(
            decoration: BoxDecoration(
              color: AppColors.accentDark.withValues(alpha: 0.78),
              borderRadius: BorderRadius.circular(4),
            ),
          ),
        ),
        Text(
          name,
          style: const TextStyle(
            color: Colors.white,
            fontSize: 52,
            height: 0.96,
            fontWeight: FontWeight.w900,
          ),
        ),
      ],
    );
  }
}
