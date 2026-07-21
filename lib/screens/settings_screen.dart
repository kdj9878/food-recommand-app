import 'dart:async';

import 'package:flutter/material.dart';

import '../app/app_constants.dart';
import '../models/user_profile.dart';
import '../navigation/slide_page_route.dart';
import '../repositories/auth_repository.dart';
import '../repositories/food_repository.dart';
import '../widgets/section_card.dart';
import '../widgets/feature_coach_overlay.dart';
import 'profile_edit_screen.dart';
import 'recommendation_list_settings_screen.dart';

/// 사용자의 추천 선호도와 계정 메뉴를 표시하는 설정 화면입니다.
class SettingsScreen extends StatefulWidget {
  /// 설정 화면을 만듭니다.
  const SettingsScreen({
    required this.foodRepository,
    required this.authRepository,
    required this.userProfile,
    this.showRecommendationSettingsTutorial = false,
    this.onRecommendationSettingsSaved,
    super.key,
  });

  /// 음식 관련 데이터를 제공하는 저장소입니다.
  final FoodRepository foodRepository;

  /// 인증 기능을 제공하는 저장소입니다.
  final AuthRepository authRepository;

  /// 현재 사용자 프로필입니다.
  final UserProfile userProfile;

  final bool showRecommendationSettingsTutorial;

  final Future<void> Function()? onRecommendationSettingsSaved;

  @override
  State<SettingsScreen> createState() => _SettingsScreenState();
}

class _SettingsScreenState extends State<SettingsScreen> {
  bool _isDeletingAccount = false;
  late bool _showRecommendationSettingsTutorial;
  final GlobalKey _recommendationSettingsKey = GlobalKey();
  Rect? _recommendationSettingsRect;
  bool _measurementScheduled = false;

  @override
  void initState() {
    super.initState();
    _showRecommendationSettingsTutorial =
        widget.showRecommendationSettingsTutorial;
  }

  @override
  Widget build(BuildContext context) {
    if (_showRecommendationSettingsTutorial) {
      _scheduleMeasurement();
    }
    return FeatureCoachOverlay(
      isVisible: _showRecommendationSettingsTutorial,
      spotlightPadding: 0,
      spotlightBuilder: (size) =>
          _recommendationSettingsRect ??
          Rect.fromLTWH(18, 180, size.width - 36, 72),
      message: '추천 음식 리스트 설정을 눌러주세요',
      instruction: '요리 유형과 카테고리를 내 취향에 맞게 선택할 수 있어요.',
      onSkip: _openRecommendationListSettingsScreen,
      child: Scaffold(
        backgroundColor: AppColors.background,
        appBar: AppBar(
          backgroundColor: AppColors.background,
          elevation: 0,
          title: const Text(
            '설정',
            style: TextStyle(fontWeight: FontWeight.w900),
          ),
        ),
        body: ListView(
          padding: const EdgeInsets.fromLTRB(18, 8, 18, 28),
          children: [
            SectionCard(
              child: ListTile(
                contentPadding: EdgeInsets.zero,
                leading: const Icon(Icons.person_rounded),
                title: const Text(
                  '프로필 변경',
                  style: TextStyle(fontWeight: FontWeight.w900),
                ),
                trailing: const Icon(Icons.chevron_right_rounded),
                onTap: _openProfileEditScreen,
              ),
            ),
            const SizedBox(height: 14),
            KeyedSubtree(
              key: _recommendationSettingsKey,
              child: SectionCard(
                child: ListTile(
                  key: const ValueKey('recommendationListSettingsButton'),
                  contentPadding: EdgeInsets.zero,
                  leading: const Icon(Icons.tune_rounded),
                  title: const Text(
                    '추천 음식 리스트 설정',
                    style: TextStyle(fontWeight: FontWeight.w900),
                  ),
                  trailing: const Icon(Icons.chevron_right_rounded),
                  onTap: _openRecommendationListSettingsScreen,
                ),
              ),
            ),
            const SizedBox(height: 14),
            SectionCard(
              child: ListTile(
                contentPadding: EdgeInsets.zero,
                leading: const Icon(
                  Icons.no_accounts_rounded,
                  color: AppColors.accent,
                ),
                title: const Text(
                  '회원 탈퇴',
                  style: TextStyle(
                    color: AppColors.accent,
                    fontWeight: FontWeight.w900,
                  ),
                ),
                trailing: const Icon(Icons.chevron_right_rounded),
                onTap: _isDeletingAccount ? null : _confirmDeleteAccount,
              ),
            ),
          ],
        ),
      ),
    );
  }

  Future<void> _openProfileEditScreen() async {
    final profile = await Navigator.of(context).push<UserProfile>(
      createSlidePageRoute<UserProfile>(
        ProfileEditScreen(
          userProfile: widget.userProfile,
          authRepository: widget.authRepository,
        ),
      ),
    );
    if (!mounted || profile == null) {
      return;
    }
    Navigator.of(context).pop<UserProfile>(profile);
  }

  Future<void> _openRecommendationListSettingsScreen() async {
    final saved = await Navigator.of(context).push<bool>(
      createSlidePageRoute<bool>(
        RecommendationListSettingsScreen(
          foodRepository: widget.foodRepository,
          authRepository: widget.authRepository,
          showTutorial: _showRecommendationSettingsTutorial,
          onTutorialCompleted: _completeRecommendationSettingsTutorial,
        ),
      ),
    );
    if (saved == true) {
      await widget.onRecommendationSettingsSaved?.call();
      if (mounted && widget.showRecommendationSettingsTutorial) {
        Navigator.of(context).pop();
      }
    }
  }

  void _completeRecommendationSettingsTutorial() {
    if (!_showRecommendationSettingsTutorial || !mounted) {
      return;
    }
    setState(() {
      _showRecommendationSettingsTutorial = false;
    });
    final onCompleted = widget.onRecommendationSettingsSaved;
    if (onCompleted != null) {
      unawaited(onCompleted());
    }
  }

  void _scheduleMeasurement() {
    if (_measurementScheduled) {
      return;
    }
    _measurementScheduled = true;
    WidgetsBinding.instance.addPostFrameCallback((_) {
      _measurementScheduled = false;
      final renderObject = _recommendationSettingsKey.currentContext
          ?.findRenderObject();
      final overlayRenderObject = context.findRenderObject();
      if (!mounted ||
          renderObject is! RenderBox ||
          overlayRenderObject is! RenderBox ||
          !renderObject.hasSize) {
        return;
      }
      final nextRect =
          renderObject.localToGlobal(
            Offset.zero,
            ancestor: overlayRenderObject,
          ) &
          renderObject.size;
      if (_recommendationSettingsRect != nextRect) {
        setState(() => _recommendationSettingsRect = nextRect);
      }
    });
  }

  Future<void> _confirmDeleteAccount() async {
    final shouldDelete = await showDialog<bool>(
      context: context,
      builder: (context) {
        return AlertDialog(
          title: const Text('회원 탈퇴'),
          content: const Text('탈퇴하면 계정과 관련 데이터가 삭제됩니다. 계속하시겠습니까?'),
          actions: [
            TextButton(
              onPressed: () => Navigator.of(context).pop(false),
              child: const Text('취소'),
            ),
            FilledButton(
              onPressed: () => Navigator.of(context).pop(true),
              style: FilledButton.styleFrom(
                backgroundColor: AppColors.accent,
                foregroundColor: Colors.white,
              ),
              child: const Text('탈퇴'),
            ),
          ],
        );
      },
    );

    if (shouldDelete != true) {
      return;
    }

    await _deleteAccount();
  }

  Future<void> _deleteAccount() async {
    setState(() {
      _isDeletingAccount = true;
    });

    try {
      await widget.authRepository.deleteAccount();
      if (!mounted) {
        return;
      }
      Navigator.of(context).pop(true);
    } on AuthException catch (error) {
      if (!mounted) {
        return;
      }
      ScaffoldMessenger.of(
        context,
      ).showSnackBar(SnackBar(content: Text(error.message)));
    } finally {
      if (mounted) {
        setState(() {
          _isDeletingAccount = false;
        });
      }
    }
  }
}
