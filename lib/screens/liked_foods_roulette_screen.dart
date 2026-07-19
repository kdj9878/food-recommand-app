import 'package:flutter/material.dart';

import '../app/app_constants.dart';
import '../models/food_item.dart';
import '../widgets/roulette_icon.dart';

/// 좋아요 한 음식을 후보로 사용하는 룰렛 화면입니다.
class LikedFoodsRouletteScreen extends StatelessWidget {
  /// 룰렛 후보 음식 목록을 받는 화면을 만듭니다.
  const LikedFoodsRouletteScreen({required this.likedFoods, super.key});

  /// 룰렛에서 추첨할 좋아요 음식 목록입니다.
  final List<FoodItem> likedFoods;

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: AppColors.background,
      appBar: AppBar(
        backgroundColor: AppColors.background,
        elevation: 0,
        title: const Text(
          '좋아요 음식 룰렛',
          style: TextStyle(fontWeight: FontWeight.w900),
        ),
      ),
      body: Center(
        child: Padding(
          padding: const EdgeInsets.all(24),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              const RouletteIcon(size: 88, color: AppColors.accent),
              const SizedBox(height: 20),
              Text(
                '${likedFoods.length}개의 음식으로 룰렛을 준비했어요.',
                textAlign: TextAlign.center,
                style: const TextStyle(
                  color: AppColors.ink,
                  fontSize: 18,
                  fontWeight: FontWeight.w900,
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
