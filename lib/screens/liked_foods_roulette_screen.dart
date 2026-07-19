import 'dart:math' as math;

import 'package:flutter/material.dart';

import '../app/app_constants.dart';
import '../models/food_item.dart';
import '../models/user_profile.dart';
import '../repositories/auth_repository.dart';
import '../repositories/food_repository.dart';
import '../widgets/network_image_view.dart';
import '../widgets/feature_coach_overlay.dart';
import 'food_detail_screen.dart';

/// 좋아요 한 음식을 후보로 사용하는 룰렛 화면입니다.
class LikedFoodsRouletteScreen extends StatefulWidget {
  /// 룰렛 후보 음식 목록을 받는 화면을 만듭니다.
  const LikedFoodsRouletteScreen({
    required this.likedFoods,
    required this.foodRepository,
    required this.authRepository,
    required this.userProfile,
    this.showTutorial = false,
    this.onTutorialCompleted,
    super.key,
  }) : assert(likedFoods.length >= 2, '룰렛 후보는 2개 이상이어야 합니다.');

  /// 룰렛에서 추첨할 좋아요 음식 목록입니다.
  final List<FoodItem> likedFoods;

  /// 당첨 음식의 상세 데이터를 제공하는 저장소입니다.
  final FoodRepository foodRepository;

  /// 상세 화면의 인증 기능을 제공하는 저장소입니다.
  final AuthRepository authRepository;

  /// 상세 화면에 전달할 현재 사용자 정보입니다.
  final UserProfile userProfile;

  final bool showTutorial;

  final VoidCallback? onTutorialCompleted;

  @override
  State<LikedFoodsRouletteScreen> createState() =>
      _LikedFoodsRouletteScreenState();
}

class _LikedFoodsRouletteScreenState extends State<LikedFoodsRouletteScreen>
    with SingleTickerProviderStateMixin {
  static const _spinDuration = Duration(milliseconds: 3200);
  static const _minimumTurns = 5;

  late final AnimationController _controller;
  final math.Random _random = math.Random();
  double _startRotation = 0;
  double _targetRotation = 0;
  FoodItem? _selectedFood;
  late UserProfile _userProfile;
  late bool _showTutorial;
  final GlobalKey _spinButtonKey = GlobalKey();
  Rect? _spinButtonRect;
  bool _spinButtonMeasurementScheduled = false;

  bool get _canSpin =>
      widget.likedFoods.length >= 2 && !_controller.isAnimating;

  @override
  void initState() {
    super.initState();
    _userProfile = widget.userProfile;
    _showTutorial = widget.showTutorial;
    _controller = AnimationController(vsync: this, duration: _spinDuration)
      ..addStatusListener(_handleAnimationStatus);
  }

  @override
  void dispose() {
    _controller
      ..removeStatusListener(_handleAnimationStatus)
      ..dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    if (_showTutorial) {
      _scheduleSpinButtonMeasurement();
    }
    return FeatureCoachOverlay(
      isVisible: _showTutorial,
      spotlightPadding: 0,
      spotlightBuilder: (size) =>
          _spinButtonRect ??
          Rect.fromLTWH(20, size.height - 86, size.width - 40, 58),
      message: '룰렛 돌리기 버튼을 눌러보세요',
      instruction: '좋아요 한 음식 중 하나를 메추리가 골라드려요.',
      onSkip: _completeTutorial,
      child: Scaffold(
        backgroundColor: AppColors.background,
        appBar: AppBar(
          backgroundColor: AppColors.background,
          elevation: 0,
          leading: IconButton(
            tooltip: '뒤로가기',
            onPressed: () => Navigator.of(context).pop(_userProfile),
            icon: const Icon(Icons.arrow_back_ios_new_rounded),
          ),
          title: const Text(
            '좋아요 음식 룰렛',
            style: TextStyle(color: AppColors.ink, fontWeight: FontWeight.w800),
          ),
          centerTitle: true,
        ),
        body: SafeArea(
          top: false,
          child: LayoutBuilder(
            builder: (context, constraints) {
              final wheelSize = math.min(
                math.min(
                  constraints.maxWidth - 40,
                  constraints.maxHeight * 0.5,
                ),
                390.0,
              );
              return Padding(
                padding: const EdgeInsets.fromLTRB(20, 8, 20, 16),
                child: Column(
                  children: [
                    Semantics(
                      label:
                          '룰렛 후보: ${widget.likedFoods.map((food) => food.name).join(', ')}',
                      child: SizedBox(
                        key: const ValueKey('likedFoodsRouletteWheel'),
                        width: wheelSize,
                        height: wheelSize + 18,
                        child: Stack(
                          alignment: Alignment.center,
                          children: [
                            AnimatedBuilder(
                              animation: _controller,
                              builder: (context, child) {
                                final progress = Curves.easeOutCubic.transform(
                                  _controller.value,
                                );
                                final rotation =
                                    _startRotation +
                                    (_targetRotation - _startRotation) *
                                        progress;
                                return Transform.rotate(
                                  angle: rotation,
                                  child: child,
                                );
                              },
                              child: CustomPaint(
                                size: Size.square(wheelSize),
                                painter: _FoodRoulettePainter(
                                  widget.likedFoods,
                                ),
                              ),
                            ),
                            Positioned(
                              top: 0,
                              child: CustomPaint(
                                size: const Size(38, 42),
                                painter: const _RoulettePointerPainter(),
                              ),
                            ),
                          ],
                        ),
                      ),
                    ),
                    const SizedBox(height: 22),
                    Expanded(
                      child: AnimatedSwitcher(
                        duration: const Duration(milliseconds: 250),
                        layoutBuilder: (currentChild, previousChildren) {
                          return Stack(
                            fit: StackFit.expand,
                            alignment: Alignment.center,
                            children: [...previousChildren, ?currentChild],
                          );
                        },
                        child: _selectedFood == null
                            ? const Center(
                                key: ValueKey('rouletteReadyMessage'),
                                child: Text(
                                  '룰렛을 돌려 오늘의 음식을 정해보세요',
                                  textAlign: TextAlign.center,
                                  style: TextStyle(
                                    color: AppColors.ink,
                                    fontSize: 16,
                                    fontWeight: FontWeight.w700,
                                  ),
                                ),
                              )
                            : Material(
                                key: const ValueKey('selectedFoodResult'),
                                color: Colors.transparent,
                                clipBehavior: Clip.antiAlias,
                                shape: RoundedRectangleBorder(
                                  side: const BorderSide(
                                    color: _RouletteColors.gold,
                                  ),
                                  borderRadius: BorderRadius.circular(16),
                                ),
                                child: InkWell(
                                  key: const ValueKey(
                                    'selectedFoodDetailButton',
                                  ),
                                  onTap: _openSelectedFoodDetail,
                                  borderRadius: BorderRadius.circular(16),
                                  child: Semantics(
                                    button: true,
                                    label: '${_selectedFood!.name} 상세 보기',
                                    child: Stack(
                                      fit: StackFit.expand,
                                      children: [
                                        NetworkImageView(
                                          url: _selectedFood!.imageUrl,
                                          semanticLabel: _selectedFood!.name,
                                        ),
                                        const DecoratedBox(
                                          decoration: BoxDecoration(
                                            gradient: LinearGradient(
                                              begin: Alignment.topCenter,
                                              end: Alignment.bottomCenter,
                                              colors: [
                                                Colors.transparent,
                                                Color(0xB8000000),
                                              ],
                                              stops: [0.35, 1],
                                            ),
                                          ),
                                        ),
                                        Positioned(
                                          left: 20,
                                          right: 20,
                                          bottom: 16,
                                          child: Text(
                                            _selectedFood!.name,
                                            textAlign: TextAlign.center,
                                            maxLines: 1,
                                            overflow: TextOverflow.ellipsis,
                                            style: const TextStyle(
                                              color: Colors.white,
                                              fontSize: 25,
                                              fontWeight: FontWeight.w900,
                                              shadows: [
                                                Shadow(
                                                  color: Colors.black54,
                                                  blurRadius: 6,
                                                ),
                                              ],
                                            ),
                                          ),
                                        ),
                                      ],
                                    ),
                                  ),
                                ),
                              ),
                      ),
                    ),
                    const SizedBox(height: 18),
                    SizedBox(
                      width: double.infinity,
                      child: KeyedSubtree(
                        key: _spinButtonKey,
                        child: FilledButton(
                          key: const ValueKey('spinLikedFoodsRouletteButton'),
                          onPressed: _canSpin ? _spin : null,
                          style: FilledButton.styleFrom(
                            backgroundColor: _RouletteColors.terracotta,
                            foregroundColor: Colors.white,
                            disabledBackgroundColor: AppColors.border,
                            disabledForegroundColor: AppColors.muted,
                            padding: const EdgeInsets.symmetric(vertical: 16),
                            shape: const StadiumBorder(),
                            textStyle: const TextStyle(
                              fontSize: 16,
                              fontWeight: FontWeight.w800,
                            ),
                          ),
                          child: Text(
                            _selectedFood == null ? '룰렛 돌리기' : '다시 돌리기',
                          ),
                        ),
                      ),
                    ),
                  ],
                ),
              );
            },
          ),
        ),
      ),
    );
  }

  void _scheduleSpinButtonMeasurement() {
    if (_spinButtonMeasurementScheduled) {
      return;
    }
    _spinButtonMeasurementScheduled = true;
    WidgetsBinding.instance.addPostFrameCallback((_) {
      _spinButtonMeasurementScheduled = false;
      final renderObject = _spinButtonKey.currentContext?.findRenderObject();
      if (!mounted || renderObject is! RenderBox || !renderObject.hasSize) {
        return;
      }
      final overlayRenderObject = context.findRenderObject();
      if (overlayRenderObject is! RenderBox) {
        return;
      }
      final nextRect =
          renderObject.localToGlobal(
            Offset.zero,
            ancestor: overlayRenderObject,
          ) &
          renderObject.size;
      if (_spinButtonRect == nextRect) {
        return;
      }
      setState(() {
        _spinButtonRect = nextRect;
      });
    });
  }

  Future<void> _openSelectedFoodDetail() async {
    final selectedFood = _selectedFood;
    if (selectedFood == null) {
      return;
    }

    final profile = await Navigator.of(context).push<UserProfile?>(
      MaterialPageRoute<UserProfile?>(
        builder: (_) => FoodDetailScreen(
          food: selectedFood,
          userProfile: _userProfile,
          foodRepository: widget.foodRepository,
          authRepository: widget.authRepository,
        ),
      ),
    );
    if (!mounted || profile == null) {
      return;
    }
    setState(() {
      _userProfile = profile;
    });
  }

  /// 모든 후보가 같은 확률을 갖도록 당첨 인덱스를 정하고 룰렛을 회전합니다.
  void _spin() {
    if (!_canSpin) {
      return;
    }
    _completeTutorial();

    final selectedIndex = _random.nextInt(widget.likedFoods.length);
    final segmentAngle = 2 * math.pi / widget.likedFoods.length;
    final currentRotation = _targetRotation;
    final desiredRotation = -selectedIndex * segmentAngle;
    final normalizedDelta = (desiredRotation - currentRotation) % (2 * math.pi);

    setState(() {
      _selectedFood = null;
      _startRotation = currentRotation;
      _targetRotation =
          currentRotation + _minimumTurns * 2 * math.pi + normalizedDelta;
    });
    _controller.forward(from: 0);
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

  void _handleAnimationStatus(AnimationStatus status) {
    if (status != AnimationStatus.completed || !mounted) {
      return;
    }

    final segmentAngle = 2 * math.pi / widget.likedFoods.length;
    final normalizedRotation = _targetRotation % (2 * math.pi);
    final selectedIndex =
        ((-normalizedRotation / segmentAngle).round() %
        widget.likedFoods.length);
    setState(() {
      _selectedFood = widget.likedFoods[selectedIndex];
    });
  }
}

abstract final class _RouletteColors {
  static const terracotta = Color(0xFFC45E3D);
  static const charcoal = Color(0xFF2F3332);
  static const ivory = Color(0xFFF4ECDD);
  static const gold = Color(0xFFB9904D);
  static const lightGold = Color(0xFFE4C88E);
}

class _FoodRoulettePainter extends CustomPainter {
  const _FoodRoulettePainter(this.foods);

  static const _colors = [
    _RouletteColors.terracotta,
    _RouletteColors.charcoal,
    _RouletteColors.ivory,
  ];

  final List<FoodItem> foods;

  @override
  void paint(Canvas canvas, Size size) {
    final center = size.center(Offset.zero);
    final radius = size.shortestSide / 2 - 8;
    final segmentAngle = 2 * math.pi / foods.length;
    final wheelRect = Rect.fromCircle(center: center, radius: radius);

    canvas.drawShadow(
      Path()..addOval(wheelRect),
      Colors.black.withValues(alpha: 0.24),
      9,
      false,
    );

    for (var index = 0; index < foods.length; index++) {
      final centerAngle = -math.pi / 2 + index * segmentAngle;
      final startAngle = centerAngle - segmentAngle / 2;
      final segmentColor = _colors[index % _colors.length];
      canvas.drawArc(
        wheelRect,
        startAngle,
        segmentAngle,
        true,
        Paint()..color = segmentColor,
      );
      canvas.drawArc(
        wheelRect,
        startAngle,
        segmentAngle,
        true,
        Paint()
          ..color = _RouletteColors.gold
          ..style = PaintingStyle.stroke
          ..strokeWidth = 1.4,
      );
      _paintFoodName(
        canvas,
        center,
        radius,
        centerAngle,
        foods[index].name,
        darkText: segmentColor == _RouletteColors.ivory,
      );
    }

    canvas.drawCircle(
      center,
      radius,
      Paint()
        ..color = _RouletteColors.gold
        ..style = PaintingStyle.stroke
        ..strokeWidth = 5.5,
    );
    canvas.drawCircle(
      center,
      22,
      Paint()
        ..color = _RouletteColors.lightGold
        ..style = PaintingStyle.fill,
    );
    canvas.drawCircle(
      center,
      22,
      Paint()
        ..color = _RouletteColors.gold
        ..style = PaintingStyle.stroke
        ..strokeWidth = 2.5,
    );
  }

  void _paintFoodName(
    Canvas canvas,
    Offset center,
    double radius,
    double angle,
    String name, {
    required bool darkText,
  }) {
    final displayName = name.length > 8 ? '${name.substring(0, 8)}…' : name;
    final textPainter = TextPainter(
      text: TextSpan(
        text: displayName,
        style: TextStyle(
          color: darkText ? AppColors.ink : Colors.white,
          fontSize: foods.length > 8 ? 11 : 14,
          fontWeight: FontWeight.w700,
        ),
      ),
      maxLines: 1,
      textDirection: TextDirection.ltr,
    )..layout(maxWidth: radius * 0.55);

    canvas.save();
    canvas.translate(center.dx, center.dy);
    canvas.rotate(angle);
    textPainter.paint(canvas, Offset(radius * 0.4, -textPainter.height / 2));
    canvas.restore();
  }

  @override
  bool shouldRepaint(_FoodRoulettePainter oldDelegate) =>
      oldDelegate.foods != foods;
}

class _RoulettePointerPainter extends CustomPainter {
  const _RoulettePointerPainter();

  @override
  void paint(Canvas canvas, Size size) {
    final path = Path()
      ..moveTo(size.width / 2, size.height)
      ..lineTo(0, 0)
      ..lineTo(size.width, 0)
      ..close();
    canvas.drawShadow(path, Colors.black, 4, false);
    canvas.drawPath(path, Paint()..color = _RouletteColors.lightGold);
    canvas.drawPath(
      path,
      Paint()
        ..color = _RouletteColors.gold
        ..style = PaintingStyle.stroke
        ..strokeWidth = 2,
    );
  }

  @override
  bool shouldRepaint(_RoulettePointerPainter oldDelegate) => false;
}
