import 'package:flutter/material.dart';

import '../app/app_constants.dart';
import '../models/user_profile.dart';
import '../models/consent_type.dart';
import '../navigation/settings_result.dart';
import '../navigation/slide_page_route.dart';
import '../repositories/auth_repository.dart';
import '../repositories/food_repository.dart';
import '../widgets/section_card.dart';
import '../widgets/feature_coach_overlay.dart';
import '../services/personal_data_processing_consent_service.dart';
import 'profile_edit_screen.dart';
import 'privacy_consent_settings_screen.dart';
import 'recommendation_list_settings_screen.dart';

/// 사용자의 추천 선호도와 계정 메뉴를 표시하는 설정 화면.
class SettingsScreen extends StatefulWidget {
  /// 설정 화면을 생성
  const SettingsScreen({
    required this.foodRepository,
    required this.authRepository,
    required this.userProfile,
    this.showRecommendationSettingsTutorial = false,
    this.onRecommendationSettingsSaved,
    this.onHistoryUsageConsentChanged,
    super.key,
  });

  /// 음식 관련 데이터를 제공하는 저장소.
  final FoodRepository foodRepository;

  /// 인증 기능을 제공하는 저장소.
  final AuthRepository authRepository;

  /// 현재 사용자 프로필.
  final UserProfile userProfile;

  /// 추천 조건 설정 안내 표시 여부
  final bool showRecommendationSettingsTutorial;

  /// 추천 조건을 저장한 뒤 실행할 콜백
  final Future<void> Function()? onRecommendationSettingsSaved;

  /// 이력 활용 동의 변경 직후 추천 목록을 초기화할 콜백
  final Future<void> Function(bool consented)? onHistoryUsageConsentChanged;

  @override
  State<SettingsScreen> createState() => _SettingsScreenState();
}

class _SettingsScreenState extends State<SettingsScreen> {
  bool _isDeletingAccount = false;
  late bool _showRecommendationSettingsTutorial;
  late UserProfile _userProfile;

  bool _recommendationSettingsTutorialCompleted = false;
  bool _recommendationSettingsTutorialCompletionReported = false;
  Rect? _recommendationSettingsRect;

  @override
  void initState() {
    super.initState();
    _showRecommendationSettingsTutorial =
        widget.showRecommendationSettingsTutorial;
    _userProfile = widget.userProfile;
  }

  @override
  Widget build(BuildContext context) {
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
            CoachSpotlightTarget(
              onRectChanged: (rect) {
                if (mounted && _recommendationSettingsRect != rect) {
                  setState(() => _recommendationSettingsRect = rect);
                }
              },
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
                key: const ValueKey('privacyConsentSettingsButton'),
                contentPadding: EdgeInsets.zero,
                leading: const Icon(Icons.privacy_tip_outlined),
                title: const Text(
                  '개인정보 및 동의 관리',
                  style: TextStyle(fontWeight: FontWeight.w900),
                ),
                subtitle: const Text('선택 동의 상태와 문서 전문을 확인합니다.'),
                trailing: const Icon(Icons.chevron_right_rounded),
                onTap: _openPrivacyConsentSettingsScreen,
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
          userProfile: _userProfile,
          authRepository: widget.authRepository,
        ),
      ),
    );
    if (!mounted || profile == null) {
      return;
    }
    _userProfile = profile;
    Navigator.of(context).pop<SettingsResult>(SettingsProfileUpdated(profile));
  }

  Future<void> _openPrivacyConsentSettingsScreen() async {
    var profileChanged = false;
    await Navigator.of(context).push<void>(
      createSlidePageRoute<void>(
        PrivacyConsentSettingsScreen(
          consentRepository: widget.authRepository,
          onConsentChanged: (type, agreed) async {
            await PersonalDataProcessingConsentService.instance.applyDecision(
              type,
              agreed,
            );
            if (type == ConsentType.googleProfile) {
              _userProfile = await widget.authRepository
                  .applyGoogleProfileConsent(
                    currentProfile: _userProfile,
                    agreed: agreed,
                  );
              profileChanged = true;
              return;
            }
            if (type != ConsentType.historyUsage) {
              return;
            }
            await widget.onHistoryUsageConsentChanged?.call(agreed);
          },
        ),
      ),
    );
    if (mounted && profileChanged) {
      Navigator.of(
        context,
      ).pop<SettingsResult>(SettingsProfileUpdated(_userProfile));
    }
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
      await _reportRecommendationSettingsCompletion();
      if (mounted && widget.showRecommendationSettingsTutorial) {
        Navigator.of(context).pop();
      }
      return;
    }
    if (_recommendationSettingsTutorialCompleted) {
      await _reportRecommendationSettingsCompletion();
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
      _recommendationSettingsTutorialCompleted = true;
    });
  }

  Future<void> _reportRecommendationSettingsCompletion() async {
    if (widget.showRecommendationSettingsTutorial &&
        _recommendationSettingsTutorialCompletionReported) {
      return;
    }
    if (widget.showRecommendationSettingsTutorial) {
      _recommendationSettingsTutorialCompletionReported = true;
    }
    await widget.onRecommendationSettingsSaved?.call();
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
      await PersonalDataProcessingConsentService.instance.reset();
      if (!mounted) {
        return;
      }
      Navigator.of(context).pop<SettingsResult>(const SettingsAccountDeleted());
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
