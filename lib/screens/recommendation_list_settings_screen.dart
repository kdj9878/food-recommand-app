import 'dart:async';

import 'package:flutter/material.dart';

import '../app/app_constants.dart';
import '../models/member_recommendation_preferences.dart';
import '../models/recommendation_option.dart';
import '../models/recommendation_preferences.dart';
import '../repositories/auth_repository.dart';
import '../repositories/food_repository.dart';
import '../widgets/feature_coach_overlay.dart';
import '../widgets/section_card.dart';

/// 회원의 추천 음식 리스트 조건을 조회하고 변경하는 화면입니다.
class RecommendationListSettingsScreen extends StatefulWidget {
  /// 추천 음식 리스트 설정 화면을 만듭니다.
  const RecommendationListSettingsScreen({
    required this.foodRepository,
    required this.authRepository,
    this.showTutorial = false,
    this.onTutorialCompleted,
    super.key,
  });

  /// 추천 음식 옵션을 제공하는 저장소입니다.
  final FoodRepository foodRepository;

  /// 회원 추천 설정을 제공하는 저장소입니다.
  final AuthRepository authRepository;

  /// 회원가입 직후 추천 조건을 처음 설정할 때 사용법을 안내합니다.
  final bool showTutorial;

  final VoidCallback? onTutorialCompleted;

  @override
  State<RecommendationListSettingsScreen> createState() =>
      _RecommendationListSettingsScreenState();
}

class _RecommendationListSettingsScreenState
    extends State<RecommendationListSettingsScreen> {
  RecommendationPreferences? _options;
  Set<String> _selectedCuisineTypeCodes = const {};
  Set<String> _selectedCategoryCodes = const {};
  String? _errorMessage;
  bool _isLoading = true;
  bool _isSaving = false;
  late bool _showTutorial;
  final GlobalKey _settingsContentKey = GlobalKey();
  Rect? _settingsContentRect;
  bool _settingsContentMeasurementScheduled = false;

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
    if (showTutorial) {
      _scheduleSettingsContentMeasurement();
    }
    return FeatureCoachOverlay(
      isVisible: showTutorial,
      spotlightPadding: 0,
      spotlightBuilder: (size) =>
          _settingsContentRect ??
          Rect.fromLTWH(18, 100, size.width - 36, size.height - 190),
      message: '내 취향에 맞는 추천 음식 리스트를 만들어보세요',
      instruction: '요리 유형과 카테고리를 선택한 뒤 아래 저장 버튼을 눌러주세요.',
      onSkip: _completeTutorial,
      child: Scaffold(
        backgroundColor: AppColors.background,
        appBar: AppBar(
          backgroundColor: AppColors.background,
          elevation: 0,
          title: const Text(
            '추천 음식 리스트 설정',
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
              KeyedSubtree(
                key: _settingsContentKey,
                child: Column(
                  children: [
                    SectionCard(
                      title: '추천받을 음식의 요리 유형',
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
                      title: '추천받을 음식의 카테고리',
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

  void _scheduleSettingsContentMeasurement() {
    if (_settingsContentMeasurementScheduled) {
      return;
    }
    _settingsContentMeasurementScheduled = true;
    WidgetsBinding.instance.addPostFrameCallback((_) {
      _settingsContentMeasurementScheduled = false;
      final renderObject = _settingsContentKey.currentContext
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
      if (_settingsContentRect == nextRect) {
        return;
      }
      setState(() {
        _settingsContentRect = nextRect;
      });
    });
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
      if (!mounted) {
        return;
      }
      setState(() {
        _options = options;
        _selectedCuisineTypeCodes = selected.cuisineTypeCodes.toSet();
        _selectedCategoryCodes = selected.categoryCodes.toSet();
        _isLoading = false;
      });
    } on AuthException catch (error) {
      _showLoadError(error.message);
    } on FoodApiException catch (error) {
      _showLoadError(error.message);
    } catch (error) {
      _showLoadError(error.toString());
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
      _showSaveError(error.toString());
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
        label: Text(isSaving ? '저장 중' : '저장'),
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
          FilledButton(onPressed: onRetry, child: const Text('다시 시도')),
        ],
      ),
    );
  }
}
