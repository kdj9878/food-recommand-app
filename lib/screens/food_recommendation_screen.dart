import 'package:flutter/material.dart';

import '../models/food_item.dart';
import '../models/user_profile.dart';
import '../repositories/food_repository.dart';
import '../repositories/settings_repository.dart';
import '../widgets/auth_action_button.dart';
import '../widgets/food_hero_card.dart';
import '../widgets/profile_menu_sheet.dart';
import 'food_detail_screen.dart';
import 'settings_screen.dart';

/// 추천 음식 카드를 한 번에 하나씩 보여주는 메인 화면입니다.
class FoodRecommendationScreen extends StatefulWidget {
  /// 음식 추천 화면을 만듭니다.
  const FoodRecommendationScreen({
    required this.foodRepository,
    required this.settingsRepository,
    this.userProfile = const UserProfile.guest(),
    super.key,
  });

  /// 추천 음식 데이터를 제공하는 저장소입니다.
  final FoodRepository foodRepository;

  /// 설정 화면 옵션을 제공하는 저장소입니다.
  final SettingsRepository settingsRepository;

  /// 상단 인증 영역에 표시할 사용자 상태입니다.
  final UserProfile userProfile;

  @override
  State<FoodRecommendationScreen> createState() =>
      _FoodRecommendationScreenState();
}

class _FoodRecommendationScreenState extends State<FoodRecommendationScreen> {
  int _currentIndex = 0;
  late UserProfile _userProfile;
  late final List<FoodItem> _foods;

  FoodItem get _food => _foods[_currentIndex];

  @override
  void initState() {
    super.initState();
    _userProfile = widget.userProfile;
    _foods = widget.foodRepository.getRecommendedFoods();
  }

  /// 현재 추천 음식을 다음 음식으로 변경하며, 마지막 항목 다음에는 첫 항목으로 돌아갑니다.
  void _showNextFood() {
    setState(() {
      _currentIndex = (_currentIndex + 1) % _foods.length;
    });
  }

  /// 현재 표시 중인 음식의 상세 화면을 엽니다.
  void _openDetail() {
    Navigator.of(context).push(
      MaterialPageRoute<void>(
        builder: (_) =>
            FoodDetailScreen(food: _food, userProfile: _userProfile),
      ),
    );
  }

  /// 로그인 화면 연결 전까지 사용하는 임시 로그인 전환 동작입니다.
  void _handleLoginPressed() {
    setState(() {
      _userProfile = const UserProfile.signedIn(name: '회원 이름');
    });
  }

  /// 프로필 메뉴를 하단 시트로 표시합니다.
  void _openProfileMenu() {
    showModalBottomSheet<void>(
      context: context,
      showDragHandle: true,
      builder: (context) {
        return ProfileMenuSheet(
          userProfile: _userProfile,
          onLikedFoodsPressed: () => Navigator.of(context).pop(),
          onSettingsPressed: _openSettingsScreen,
          onBugReportPressed: () => Navigator.of(context).pop(),
          onLogoutPressed: () {
            Navigator.of(context).pop();
            setState(() {
              _userProfile = const UserProfile.guest();
            });
          },
        );
      },
    );
  }

  /// 프로필 메뉴를 닫고 설정 화면으로 이동합니다.
  void _openSettingsScreen() {
    Navigator.of(context).pop();
    Navigator.of(context).push(_createSettingsRoute());
  }

  Route<void> _createSettingsRoute() {
    return PageRouteBuilder<void>(
      pageBuilder: (_, _, _) =>
          SettingsScreen(settingsRepository: widget.settingsRepository),
      transitionsBuilder: (_, animation, _, child) {
        final offsetAnimation =
            Tween<Offset>(begin: const Offset(1, 0), end: Offset.zero).animate(
              CurvedAnimation(parent: animation, curve: Curves.easeOutCubic),
            );

        return SlideTransition(position: offsetAnimation, child: child);
      },
    );
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      body: SafeArea(
        child: Padding(
          padding: const EdgeInsets.fromLTRB(18, 18, 18, 20),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  const Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          '추천 음식',
                          style: TextStyle(
                            color: Color(0xFFA83A22),
                            fontWeight: FontWeight.w800,
                          ),
                        ),
                        SizedBox(height: 4),
                        Text(
                          '오늘 뭐 먹지',
                          style: TextStyle(
                            fontSize: 30,
                            height: 1.08,
                            fontWeight: FontWeight.w900,
                          ),
                        ),
                      ],
                    ),
                  ),
                  AuthActionButton(
                    userProfile: _userProfile,
                    onLoginPressed: _handleLoginPressed,
                    onProfilePressed: _openProfileMenu,
                  ),
                ],
              ),
              const SizedBox(height: 18),
              Expanded(
                child: GestureDetector(
                  onTap: _openDetail,
                  onHorizontalDragEnd: (details) {
                    final velocity = details.primaryVelocity ?? 0;
                    if (velocity.abs() > 120) {
                      _showNextFood();
                    }
                  },
                  child: AnimatedSwitcher(
                    duration: const Duration(milliseconds: 260),
                    transitionBuilder: (child, animation) {
                      final offset = Tween<Offset>(
                        begin: const Offset(0.18, 0),
                        end: Offset.zero,
                      ).animate(animation);
                      return FadeTransition(
                        opacity: animation,
                        child: SlideTransition(position: offset, child: child),
                      );
                    },
                    child: FoodHeroCard(key: ValueKey(_food.name), food: _food),
                  ),
                ),
              ),
              const SizedBox(height: 16),
              Row(
                mainAxisAlignment: MainAxisAlignment.center,
                children: List.generate(
                  _foods.length,
                  (index) => AnimatedContainer(
                    duration: const Duration(milliseconds: 180),
                    width: index == _currentIndex ? 26 : 9,
                    height: 9,
                    margin: const EdgeInsets.symmetric(horizontal: 4),
                    decoration: BoxDecoration(
                      color: index == _currentIndex
                          ? const Color(0xFFE3522F)
                          : const Color(0xFFD6CBBE),
                      borderRadius: BorderRadius.circular(999),
                    ),
                  ),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
