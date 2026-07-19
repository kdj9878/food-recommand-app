import 'package:flutter/material.dart';

import '../app/app_constants.dart';
import '../models/user_profile.dart';
import '../navigation/slide_page_route.dart';
import '../repositories/auth_repository.dart';
import '../repositories/food_repository.dart';
import '../widgets/section_card.dart';
import 'profile_edit_screen.dart';
import 'recommendation_list_settings_screen.dart';

/// 사용자의 추천 선호도와 계정 메뉴를 표시하는 설정 화면입니다.
class SettingsScreen extends StatefulWidget {
  /// 설정 화면을 만듭니다.
  const SettingsScreen({
    required this.foodRepository,
    required this.authRepository,
    required this.userProfile,
    super.key,
  });

  /// 음식 관련 데이터를 제공하는 저장소입니다.
  final FoodRepository foodRepository;

  /// 인증 기능을 제공하는 저장소입니다.
  final AuthRepository authRepository;

  /// 현재 사용자 프로필입니다.
  final UserProfile userProfile;

  @override
  State<SettingsScreen> createState() => _SettingsScreenState();
}

class _SettingsScreenState extends State<SettingsScreen> {
  bool _isDeletingAccount = false;

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: AppColors.background,
      appBar: AppBar(
        backgroundColor: AppColors.background,
        elevation: 0,
        title: const Text('설정', style: TextStyle(fontWeight: FontWeight.w900)),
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
          SectionCard(
            child: ListTile(
              contentPadding: EdgeInsets.zero,
              leading: const Icon(Icons.help_outline_rounded),
              title: const Text(
                '사용 방법 다시 보기',
                style: TextStyle(fontWeight: FontWeight.w900),
              ),
              trailing: const Icon(Icons.chevron_right_rounded),
              onTap: _openOnboardingScreen,
            ),
          ),
          const SizedBox(height: 14),
          SectionCard(
            child: ListTile(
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
    );
  }

  Future<void> _openOnboardingScreen() async {
    final scope = await showDialog<TutorialReplayScope>(
      context: context,
      builder: (context) {
        return SimpleDialog(
          title: const Text('다시 볼 사용 방법'),
          children: [
            for (final option in const [
              (TutorialReplayScope.core, '기본 사용법'),
              (TutorialReplayScope.like, '좋아요 사용법'),
              (TutorialReplayScope.roulette, '룰렛 사용법'),
              (TutorialReplayScope.all, '전체 안내'),
            ])
              SimpleDialogOption(
                onPressed: () => Navigator.of(context).pop(option.$1),
                child: Padding(
                  padding: const EdgeInsets.symmetric(vertical: 8),
                  child: Text(
                    option.$2,
                    style: const TextStyle(fontWeight: FontWeight.w800),
                  ),
                ),
              ),
          ],
        );
      },
    );
    if (!mounted || scope == null) {
      return;
    }
    Navigator.of(context).pop(TutorialReplayRequest(scope));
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
    await Navigator.of(context).push<void>(
      createSlidePageRoute<void>(
        RecommendationListSettingsScreen(
          foodRepository: widget.foodRepository,
          authRepository: widget.authRepository,
        ),
      ),
    );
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

/// 설정 화면에서 실제 화면 사용 안내를 다시 시작하도록 요청합니다.
class TutorialReplayRequest {
  const TutorialReplayRequest(this.scope);

  final TutorialReplayScope scope;
}

enum TutorialReplayScope { core, like, roulette, all }
