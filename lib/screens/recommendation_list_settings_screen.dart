import '../l10n/l10n.dart';
import '../services/language_aware_state.dart';

import 'dart:async';

import 'package:flutter/material.dart';

import '../utils/user_error_message.dart';
import '../app/app_constants.dart';
import '../models/member_recommendation_preferences.dart';
import '../models/recommendation_option.dart';
import '../models/recommendation_preferences.dart';
import '../repositories/auth_repository.dart';
import '../repositories/food_repository.dart';
import '../widgets/feature_coach_overlay.dart';
import '../widgets/section_card.dart';

/// 회원의 추천 음식 리스트 조건을 조회하고 변경하는 화면.
class RecommendationListSettingsScreen extends StatefulWidget {
  /// 추천 음식 리스트 설정 화면을 생성
  const RecommendationListSettingsScreen({
    required this.foodRepository,
    required this.authRepository,
    this.showTutorial = false,
    this.onTutorialCompleted,
    super.key,
  });

  /// 추천 음식 옵션을 제공하는 저장소.
  final FoodRepository foodRepository;

  /// 회원 추천 설정을 제공하는 저장소.
  final AuthRepository authRepository;

  /// 회원가입 직후 추천 조건을 처음 설정할 때 사용법을 안내.
  final bool showTutorial;

  /// 추천 조건 설정 안내 완료 콜백
  final VoidCallback? onTutorialCompleted;

  @override
  State<RecommendationListSettingsScreen> createState() =>
      _RecommendationListSettingsScreenState();
}

class _RecommendationListSettingsScreenState
    extends State<RecommendationListSettingsScreen>
    with LanguageAwareState<RecommendationListSettingsScreen> {
  RecommendationPreferences? _options;
  Set<String> _selectedCuisineTypeCodes = const {};
  Set<String> _selectedCategoryCodes = const {};
  String? _errorMessage;
  bool _isLoading = true;
  bool _isSaving = false;
  bool _hasLoadedSelection = false;
  late bool _showTutorial;
  Rect? _settingsContentRect;

  @override
  void onLanguageChanged() {
    setState(() {
      _options = null;
      _errorMessage = null;
      _isLoading = true;
    });
    // 최초 회원 설정이 아직 없으면 라벨과 함께 선택 코드도 새 언어에서 조회
    unawaited(_hasLoadedSelection ? _reloadOptionLabels() : _loadSettings());
  }

  Future<void> _reloadOptionLabels() async {
    final generation = contentGeneration;
    try {
      final options = await widget.foodRepository
          .getRecommendationPreferences();
      if (!isCurrentContent(generation)) return;
      setState(() {
        _options = options;
        _isLoading = false;
      });
    } catch (error) {
      if (isCurrentContent(generation)) {
        _showLoadError(
          userErrorMessage(error, fallback: appL10n.preferencesLoadFailed),
        );
      }
    }
  }

  @override
  void initState() {
    super.initState();
    _showTutorial = widget.showTutorial;
    unawaited(_loadSettings());
  }

  @override
  Widget build(BuildContext context) {
    final options = _options;
    final showTutorial = _showTutorial && !_isLoading && options != null;
    return FeatureCoachOverlay(
      isVisible: showTutorial,
      spotlightPadding: 0,
      spotlightBuilder: (size) =>
          _settingsContentRect ??
          Rect.fromLTWH(18, 100, size.width - 36, size.height - 190),
      message: context.l10n.preferencesTutorial,
      instruction: context.l10n.preferencesTutorialInstruction,
      onSkip: _completeTutorial,
      child: Scaffold(
        backgroundColor: AppColors.background,
        appBar: AppBar(
          backgroundColor: AppColors.background,
          elevation: 0,
          title: Text(
            context.l10n.recommendationSettings,
            style: TextStyle(fontWeight: FontWeight.w900),
          ),
        ),
        body: ListView(
          key: const ValueKey('recommendationSettingsList'),
          padding: const EdgeInsets.fromLTRB(18, 8, 18, 28),
          children: [
            if (_isLoading)
              const _LoadingCard()
            else if (_errorMessage != null)
              _ErrorCard(message: _errorMessage!, onRetry: _loadSettings)
            else if (options != null)
              CoachSpotlightTarget(
                onRectChanged: (rect) {
                  if (mounted && _settingsContentRect != rect) {
                    setState(() => _settingsContentRect = rect);
                  }
                },
                child: Column(
                  children: [
                    SectionCard(
                      title: context.l10n.preferredCuisines,
                      child: _OptionWrap(
                        options: options.cuisineTypes,
                        selectedCodes: _selectedCuisineTypeCodes,
                        onSelected: (option) => _toggleOption(
                          _RecommendationOptionGroup.cuisineType,
                          option.code,
                        ),
                      ),
                    ),
                    const SizedBox(height: 14),
                    SectionCard(
                      title: context.l10n.preferredCategories,
                      child: _OptionWrap(
                        options: options.categories,
                        selectedCodes: _selectedCategoryCodes,
                        onSelected: (option) => _toggleOption(
                          _RecommendationOptionGroup.category,
                          option.code,
                        ),
                      ),
                    ),
                  ],
                ),
              ),
          ],
        ),
        bottomNavigationBar: _SaveBar(
          isVisible: !_isLoading && _errorMessage == null && options != null,
          isSaving: _isSaving,
          onPressed: _saveSettings,
        ),
      ),
    );
  }

  void _completeTutorial() {
    if (!_showTutorial) {
      return;
    }
    setState(() {
      _showTutorial = false;
    });
    widget.onTutorialCompleted?.call();
  }

  Future<void> _loadSettings() async {
    final generation = contentGeneration;
    setState(() {
      _isLoading = true;
      _errorMessage = null;
    });

    try {
      final optionsFuture = widget.foodRepository
          .getRecommendationPreferences();
      final selectedFuture = widget.authRepository
          .getRecommendationPreferences();
      final options = await optionsFuture;
      final selected = await selectedFuture;
      if (!isCurrentContent(generation)) {
        return;
      }
      setState(() {
        _options = options;
        _selectedCuisineTypeCodes = selected.cuisineTypeCodes.toSet();
        _selectedCategoryCodes = selected.categoryCodes.toSet();
        _hasLoadedSelection = true;
        _isLoading = false;
      });
    } on AuthException catch (error) {
      if (!isCurrentContent(generation)) return;
      _showLoadError(error.message);
    } on FoodApiException catch (error) {
      if (!isCurrentContent(generation)) return;
      _showLoadError(error.message);
    } catch (error) {
      if (!isCurrentContent(generation)) return;
      _showLoadError(
        userErrorMessage(error, fallback: appL10n.preferencesLoadFailed),
      );
    }
  }

  void _showLoadError(String message) {
    if (!mounted) {
      return;
    }
    setState(() {
      _errorMessage = message;
      _isLoading = false;
    });
  }

  void _toggleOption(_RecommendationOptionGroup group, String code) {
    final shouldCompleteTutorial = _showTutorial;
    setState(() {
      _showTutorial = false;
      final selectedCodes = switch (group) {
        _RecommendationOptionGroup.cuisineType => _selectedCuisineTypeCodes,
        _RecommendationOptionGroup.category => _selectedCategoryCodes,
      };
      final nextCodes = Set<String>.of(selectedCodes);
      if (!nextCodes.remove(code)) {
        nextCodes.add(code);
      }
      switch (group) {
        case _RecommendationOptionGroup.cuisineType:
          _selectedCuisineTypeCodes = nextCodes;
        case _RecommendationOptionGroup.category:
          _selectedCategoryCodes = nextCodes;
      }
    });
    if (shouldCompleteTutorial) {
      widget.onTutorialCompleted?.call();
    }
  }

  Future<void> _saveSettings() async {
    if (_isSaving) {
      return;
    }
    final shouldCompleteTutorial = _showTutorial;
    setState(() {
      _isSaving = true;
      _showTutorial = false;
    });
    if (shouldCompleteTutorial) {
      widget.onTutorialCompleted?.call();
    }
    try {
      await widget.authRepository.updateRecommendationPreferences(
        MemberRecommendationPreferences(
          cuisineTypeCodes: _selectedCuisineTypeCodes.toList(),
          categoryCodes: _selectedCategoryCodes.toList(),
        ),
      );
      if (!mounted) {
        return;
      }
      Navigator.of(context).pop(true);
    } on AuthException catch (error) {
      _showSaveError(error.message);
    } catch (error) {
      _showSaveError(
        userErrorMessage(error, fallback: appL10n.preferencesSaveFailed),
      );
    }
  }

  void _showSaveError(String message) {
    if (!mounted) {
      return;
    }
    setState(() {
      _isSaving = false;
    });
    ScaffoldMessenger.of(
      context,
    ).showSnackBar(SnackBar(content: Text(message)));
  }
}

enum _RecommendationOptionGroup { cuisineType, category }

class _SaveBar extends StatelessWidget {
  const _SaveBar({
    required this.isVisible,
    required this.isSaving,
    required this.onPressed,
  });

  final bool isVisible;
  final bool isSaving;
  final VoidCallback onPressed;

  @override
  Widget build(BuildContext context) {
    if (!isVisible) {
      return const SizedBox.shrink();
    }
    return SafeArea(
      minimum: const EdgeInsets.fromLTRB(18, 10, 18, 18),
      child: FilledButton.icon(
        onPressed: isSaving ? null : onPressed,
        icon: isSaving
            ? const SizedBox.square(
                dimension: 18,
                child: CircularProgressIndicator.adaptive(strokeWidth: 2),
              )
            : const Icon(Icons.save_rounded),
        label: Text(isSaving ? context.l10n.saving : context.l10n.save),
      ),
    );
  }
}

class _OptionWrap extends StatelessWidget {
  const _OptionWrap({
    required this.options,
    required this.selectedCodes,
    required this.onSelected,
  });

  final List<RecommendationOption> options;
  final Set<String> selectedCodes;
  final ValueChanged<RecommendationOption> onSelected;

  @override
  Widget build(BuildContext context) {
    return Wrap(
      spacing: 8,
      runSpacing: 8,
      children: [
        for (final option in options)
          FilterChip(
            label: Text(option.name),
            selected: selectedCodes.contains(option.code),
            onSelected: (_) => onSelected(option),
            showCheckmark: false,
            selectedColor: AppColors.ink,
            backgroundColor: AppColors.background,
            side: BorderSide(
              color: selectedCodes.contains(option.code)
                  ? AppColors.ink
                  : AppColors.border,
            ),
            labelStyle: TextStyle(
              color: selectedCodes.contains(option.code)
                  ? Colors.white
                  : AppColors.muted,
              fontWeight: FontWeight.w800,
            ),
          ),
      ],
    );
  }
}

class _LoadingCard extends StatelessWidget {
  const _LoadingCard();

  @override
  Widget build(BuildContext context) {
    return const SectionCard(
      child: Center(
        child: Padding(
          padding: EdgeInsets.all(18),
          child: CircularProgressIndicator.adaptive(),
        ),
      ),
    );
  }
}

class _ErrorCard extends StatelessWidget {
  const _ErrorCard({required this.message, required this.onRetry});

  final String message;
  final VoidCallback onRetry;

  @override
  Widget build(BuildContext context) {
    return SectionCard(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Text(
            message,
            style: const TextStyle(
              color: AppColors.muted,
              fontWeight: FontWeight.w700,
            ),
          ),
          const SizedBox(height: 12),
          FilledButton(onPressed: onRetry, child: Text(context.l10n.retry)),
        ],
      ),
    );
  }
}
