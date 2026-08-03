import 'dart:async';

import 'package:flutter/material.dart';

import '../app/app_constants.dart';
import '../models/user_profile.dart';
import '../models/history_usage_consent.dart';
import '../navigation/settings_result.dart';
import '../navigation/slide_page_route.dart';
import '../repositories/auth_repository.dart';
import '../repositories/food_repository.dart';
import '../repositories/history_usage_consent_repository.dart';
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
    this.onHistoryUsageConsentChanged,
    super.key,
  });

  /// 음식 관련 데이터를 제공하는 저장소입니다.
  final FoodRepository foodRepository;

  /// 인증 기능을 제공하는 저장소입니다.
  final AuthRepository authRepository;

  /// 현재 사용자 프로필입니다.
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
  /// 동의 상태 조회 실패 시 표시하는 사용자용 안내
  static const _historyUsageConsentLoadFailureMessage =
      '검색 이력 활용 설정을 불러오지 못했습니다. 잠시 후 다시 시도해 주세요.';

  /// 동의 상태 변경 실패 시 표시하는 사용자용 안내
  static const _historyUsageConsentUpdateFailureMessage =
      '검색 이력 활용 설정을 변경하지 못했습니다. 잠시 후 다시 시도해 주세요.';

  bool _isDeletingAccount = false;
  late bool _showRecommendationSettingsTutorial;

  /// 추천 조건 안내 다음에 검색 이력 활용 항목을 안내할지 여부
  bool _showHistoryUsageConsentTutorial = false;

  bool _recommendationSettingsTutorialCompleted = false;
  bool _recommendationSettingsTutorialCompletionReported = false;
  Rect? _recommendationSettingsRect;

  /// 검색 이력 활용 안내에서 강조할 설정 항목의 화면 좌표
  Rect? _historyUsageConsentRect;

  HistoryUsageConsent? _historyUsageConsent;
  bool _isLoadingHistoryUsageConsent = false;
  bool _isUpdatingHistoryUsageConsent = false;
  String? _historyUsageConsentError;

  @override
  void initState() {
    super.initState();
    _showRecommendationSettingsTutorial =
        widget.showRecommendationSettingsTutorial;
    unawaited(_loadHistoryUsageConsent());
  }

  @override
  Widget build(BuildContext context) {
    final showHistoryUsageConsentTutorial =
        _showHistoryUsageConsentTutorial &&
        widget.authRepository is HistoryUsageConsentRepository;
    return FeatureCoachOverlay(
      isVisible:
          _showRecommendationSettingsTutorial ||
          showHistoryUsageConsentTutorial,
      spotlightPadding: 0,
      spotlightBuilder: (size) => showHistoryUsageConsentTutorial
          ? _historyUsageConsentRect ??
                Rect.fromLTWH(18, 266, size.width - 36, 96)
          : _recommendationSettingsRect ??
                Rect.fromLTWH(18, 180, size.width - 36, 72),
      message: showHistoryUsageConsentTutorial
          ? '검색 이력 활용 여부를 선택해 주세요'
          : '추천 음식 리스트 설정을 눌러주세요',
      instruction: showHistoryUsageConsentTutorial
          ? '동의하면 검색과 선택 이력을 개인화 추천에 활용해요. 설정에서 언제든 변경할 수 있어요.'
          : '요리 유형과 카테고리를 내 취향에 맞게 선택할 수 있어요.',
      onSkip: showHistoryUsageConsentTutorial
          ? _completeHistoryUsageConsentTutorial
          : _openRecommendationListSettingsScreen,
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
            if (widget.authRepository is HistoryUsageConsentRepository) ...[
              CoachSpotlightTarget(
                onRectChanged: (rect) {
                  if (mounted && _historyUsageConsentRect != rect) {
                    setState(() => _historyUsageConsentRect = rect);
                  }
                },
                child: SectionCard(child: _buildHistoryUsageConsentTile()),
              ),
              const SizedBox(height: 14),
            ],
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

  /// 서버의 현재 이력 활용 동의 상태를 설정 화면에 불러옵니다.
  Future<void> _loadHistoryUsageConsent() async {
    final repository = widget.authRepository;
    if (repository is! HistoryUsageConsentRepository) {
      return;
    }
    final historyUsageConsentRepository =
        repository as HistoryUsageConsentRepository;
    setState(() {
      _isLoadingHistoryUsageConsent = true;
      _historyUsageConsentError = null;
    });
    try {
      final consent = await historyUsageConsentRepository
          .getHistoryUsageConsent();
      if (!mounted) return;
      setState(() => _historyUsageConsent = consent);
    } on AuthException {
      if (!mounted) return;
      // 서버 내부 메시지나 구현 정보가 설정 화면에 그대로 노출되지 않도록 치환
      setState(
        () =>
            _historyUsageConsentError = _historyUsageConsentLoadFailureMessage,
      );
    } finally {
      if (mounted) {
        setState(() => _isLoadingHistoryUsageConsent = false);
      }
    }
  }

  /// 이력 활용 동의 상태와 오류·진행 상태를 표시하는 설정 항목을 만듭니다.
  Widget _buildHistoryUsageConsentTile() {
    if (_isLoadingHistoryUsageConsent && _historyUsageConsent == null) {
      return const ListTile(
        key: ValueKey('historyUsageConsentLoading'),
        title: Text('검색 이력 활용'),
        trailing: SizedBox.square(
          dimension: 22,
          child: CircularProgressIndicator(strokeWidth: 2),
        ),
      );
    }
    final consent = _historyUsageConsent;
    return ListTile(
      contentPadding: EdgeInsets.zero,
      title: const Text(
        '검색 이력 활용',
        style: TextStyle(fontWeight: FontWeight.w900),
      ),
      subtitle: Text(_historyUsageConsentError ?? '검색과 선택 이력을 개인화 추천에 활용합니다.'),
      trailing: Switch(
        key: const ValueKey('historyUsageConsentSwitch'),
        value: consent?.consented ?? false,
        onChanged: consent == null || _isUpdatingHistoryUsageConsent
            ? null
            : _requestHistoryUsageConsentUpdate,
      ),
    );
  }

  /// 동의는 즉시 반영하고 철회는 데이터 삭제 영향을 확인한 뒤 반영합니다.
  Future<void> _requestHistoryUsageConsentUpdate(bool consented) async {
    if (consented) {
      await _updateHistoryUsageConsent(consented: true);
      return;
    }

    final confirmed = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: const Text('검색 이력 활용 동의를 철회할까요?'),
        content: const Text('동의를 철회하면 검색 선호도 집계 데이터가 삭제되고 공통 추천으로 전환됩니다.'),
        actions: [
          TextButton(
            onPressed: () => Navigator.of(context).pop(false),
            child: const Text('취소'),
          ),
          FilledButton(
            onPressed: () => Navigator.of(context).pop(true),
            child: const Text('동의 철회'),
          ),
        ],
      ),
    );
    if (confirmed == true && mounted) {
      // 사용자가 삭제 영향을 확인한 경우에만 서버 철회 요청 실행
      await _updateHistoryUsageConsent(consented: false);
    }
  }

  /// 설정 화면에서 선택한 동의 상태를 서버에 저장합니다.
  Future<void> _updateHistoryUsageConsent({required bool consented}) async {
    final repository = widget.authRepository;
    final current = _historyUsageConsent;
    if (repository is! HistoryUsageConsentRepository || current == null) {
      return;
    }
    final historyUsageConsentRepository =
        repository as HistoryUsageConsentRepository;
    setState(() {
      _isUpdatingHistoryUsageConsent = true;
      _historyUsageConsentError = null;
    });
    try {
      final updated = await historyUsageConsentRepository
          .updateHistoryUsageConsent(
            consented: consented,
            policyVersion: consented ? current.currentPolicyVersion : null,
          );
      if (!mounted) return;
      setState(() => _historyUsageConsent = updated);
      await widget.onHistoryUsageConsentChanged?.call(updated.consented);
      if (_showHistoryUsageConsentTutorial) {
        await _finishPostSignupSettingsTutorial();
      }
    } on AuthException {
      if (!mounted) return;
      // 서버 응답 원문 대신 사용자가 취할 수 있는 재시도 안내만 표시
      setState(
        () => _historyUsageConsentError =
            _historyUsageConsentUpdateFailureMessage,
      );
    } finally {
      if (mounted) {
        setState(() => _isUpdatingHistoryUsageConsent = false);
      }
    }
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
    Navigator.of(context).pop<SettingsResult>(SettingsProfileUpdated(profile));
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
      if (_showHistoryUsageConsentTutorial) {
        // 추천 조건 저장 뒤 설정 화면에서 다음 이력 활용 안내를 계속 표시
        return;
      }
      await _reportRecommendationSettingsCompletion();
      if (mounted && widget.showRecommendationSettingsTutorial) {
        Navigator.of(context).pop();
      }
      return;
    }
    if (_recommendationSettingsTutorialCompleted) {
      if (_showHistoryUsageConsentTutorial) {
        return;
      }
      await _reportRecommendationSettingsCompletion();
    }
  }

  void _completeRecommendationSettingsTutorial() {
    if (!_showRecommendationSettingsTutorial || !mounted) {
      return;
    }
    setState(() {
      _showRecommendationSettingsTutorial = false;
      _recommendationSettingsTutorialCompleted = true;
      _showHistoryUsageConsentTutorial =
          widget.authRepository is HistoryUsageConsentRepository;
    });
  }

  /// 검색 이력 활용 안내를 건너뛰고 회원가입 후 설정 안내를 완료합니다.
  void _completeHistoryUsageConsentTutorial() {
    unawaited(_finishPostSignupSettingsTutorial());
  }

  /// 회원가입 후 설정 안내를 한 번만 완료 처리하고 추천 화면으로 돌아갑니다.
  Future<void> _finishPostSignupSettingsTutorial() async {
    if (!_showHistoryUsageConsentTutorial) {
      return;
    }
    setState(() => _showHistoryUsageConsentTutorial = false);
    await _reportRecommendationSettingsCompletion();
    if (mounted && widget.showRecommendationSettingsTutorial) {
      Navigator.of(context).pop();
    }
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
