import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/models/food_item.dart';
import 'package:recommend_food_app/models/member_recommendation_preferences.dart';
import 'package:recommend_food_app/models/recommendation_filter.dart';
import 'package:recommend_food_app/models/recommendation_option.dart';
import 'package:recommend_food_app/models/recommendation_preferences.dart';
import 'package:recommend_food_app/models/release_note.dart';
import 'package:recommend_food_app/models/optional_consent.dart';
import 'package:recommend_food_app/models/consent_type.dart';
import 'package:recommend_food_app/models/user_profile.dart';
import 'package:recommend_food_app/repositories/mock_auth_repository.dart';
import 'package:recommend_food_app/repositories/release_notes_repository.dart';
import 'package:recommend_food_app/screens/food_detail_screen.dart';
import 'package:recommend_food_app/screens/food_recommendation_screen.dart';
import 'package:recommend_food_app/screens/liked_foods_roulette_screen.dart';
import 'package:recommend_food_app/screens/recommendation_list_settings_screen.dart';
import 'package:recommend_food_app/screens/release_notes_screen.dart';
import 'package:recommend_food_app/screens/privacy_consent_settings_screen.dart';
import 'package:recommend_food_app/services/app_language_controller.dart';
import 'package:recommend_food_app/widgets/localized_material_app.dart';
import 'package:shared_preferences_platform_interface/shared_preferences_async_platform_interface.dart';

import 'helpers/language_test_preferences.dart';
import 'helpers/test_food_repository.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();
  final store = LanguageTestPreferences();
  setUp(() async {
    SharedPreferencesAsyncPlatform.instance = store;
    await AppLanguageController.instance.select('ko');
    await AppLanguageController.instance.initialize();
  });

  test('목 동의 문서도 언어 변경마다 제목을 새 언어로 조회', () async {
    const repository = MockAuthRepository();
    final korean = await repository.getConsentDocuments();
    expect(korean.first.title, '서비스 이용약관');
    await AppLanguageController.instance.select('ja');
    final japanese = await repository.getConsentDocuments();
    expect(japanese.first.title, 'サービス利用規約');
    expect(
      japanese.map((document) => document.id),
      korean.map((document) => document.id),
    );
    await AppLanguageController.instance.select('ko');
    expect((await repository.getConsentDocuments()).first.title, '서비스 이용약관');
  });

  testWidgets('상세 탭은 한국어·일본어 왕복 전환과 화면 재진입 때 현재 언어 표시', (tester) async {
    Widget detail() => LocalizedMaterialApp(
      home: FoodDetailScreen(
        food: _food(AppLanguageController.instance.languageCode),
        userProfile: const UserProfile.guest(),
        foodRepository: _Foods(),
        authRepository: const MockAuthRepository(),
      ),
    );
    await tester.pumpWidget(detail());
    await tester.pumpAndSettle();
    for (final language in ['ko', 'ja', 'ko']) {
      await AppLanguageController.instance.select(language);
      await tester.pumpAndSettle();
      final labels = language == 'ja'
          ? ['説明', '動画', 'AIかんたんレシピ']
          : ['설명', '먹방 영상', 'AI 간단 레시피'];
      for (final label in labels) {
        expect(find.text(label), findsOneWidget);
      }
      expect(find.text(language == 'ja' ? '먹방 영상' : '動画'), findsNothing);
    }
    await tester.pumpWidget(const SizedBox.shrink());
    await AppLanguageController.instance.select('ja');
    await tester.pumpWidget(detail());
    await tester.pumpAndSettle();
    expect(find.text('説明'), findsOneWidget);
    expect(find.text('動画'), findsOneWidget);
    expect(find.text('AIかんたんレシピ'), findsOneWidget);
    expect(find.text('먹방 영상'), findsNothing);
    expect(tester.takeException(), isNull);
    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets('업데이트 언어 변경은 이전 페이지를 비우고 첫 페이지부터 재조회', (tester) async {
    final repository = _Updates();
    await tester.pumpWidget(
      LocalizedMaterialApp(home: ReleaseNotesScreen(repository: repository)),
    );
    await tester.pumpAndSettle();
    expect(find.textContaining('한국어 업데이트'), findsOneWidget);
    await AppLanguageController.instance.select('ja');
    await tester.pumpAndSettle();
    expect(find.textContaining('日本語の更新'), findsOneWidget);
    expect(find.textContaining('한국어 업데이트'), findsNothing);
    expect(repository.cursors, [null, null]);
    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets('동의 설정의 표시 언어가 바뀌어도 이미 제출한 동의는 유지', (tester) async {
    await tester.pumpWidget(
      LocalizedMaterialApp(
        home: PrivacyConsentSettingsScreen(consentRepository: _Consents()),
      ),
    );
    await tester.pumpAndSettle();
    expect(find.text('한국어 동의'), findsOneWidget);
    await AppLanguageController.instance.select('ja');
    await tester.pumpAndSettle();
    expect(find.text('日本語の同意'), findsOneWidget);
    expect(find.text('한국어 동의'), findsNothing);
    expect(tester.widget<Switch>(find.byType(Switch)).value, isTrue);
    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets('추천 언어 변경은 새 음식명으로 교체하고 한국어 재등장 방지', (tester) async {
    await tester.pumpWidget(
      LocalizedMaterialApp(
        home: FoodRecommendationScreen(
          foodRepository: _Foods(),
          authRepository: const MockAuthRepository(),
        ),
      ),
    );
    await tester.pumpAndSettle();
    expect(find.text('한국어 음식'), findsOneWidget);
    await AppLanguageController.instance.select('ja');
    await tester.pumpAndSettle();
    expect(find.text('日本語の料理'), findsOneWidget);
    expect(find.text('한국어 음식'), findsNothing);
    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets('상세 언어 조회 실패는 기존 본문을 숨기고 재시도로 새 언어 표시', (tester) async {
    final repository = _Foods()..failJapaneseDetail = true;
    await tester.pumpWidget(
      LocalizedMaterialApp(
        home: FoodDetailScreen(
          food: _food('ko'),
          userProfile: const UserProfile.guest(),
          foodRepository: repository,
          authRepository: const MockAuthRepository(),
        ),
      ),
    );
    await tester.pumpAndSettle();
    expect(find.text('한국어 음식'), findsWidgets);
    await AppLanguageController.instance.select('ja');
    await tester.pumpAndSettle();
    expect(find.text('한국어 음식'), findsNothing);
    expect(find.text('再試行'), findsOneWidget);
    repository.failJapaneseDetail = false;
    await tester.tap(find.text('再試行'));
    await tester.pumpAndSettle();
    expect(find.text('日本語の料理'), findsWidgets);
    expect(tester.takeException(), isNull);
    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets('룰렛은 언어 변경 후 후보 ID를 유지하고 이름을 새로 조회', (tester) async {
    final repository = _Foods();
    await tester.pumpWidget(
      LocalizedMaterialApp(
        home: LikedFoodsRouletteScreen(
          likedFoods: [
            _food('ko'),
            _food('ko', id: '2'),
          ],
          foodRepository: repository,
          authRepository: const MockAuthRepository(),
          userProfile: const UserProfile.signedIn(),
        ),
      ),
    );
    await tester.pumpAndSettle();
    await AppLanguageController.instance.select('ja');
    await tester.pumpAndSettle();
    expect(repository.likesRequests, 1);
    expect(find.text('한국어 음식'), findsNothing);
    expect(find.bySemanticsLabel(RegExp('日本語の料理, 日本語の料理')), findsOneWidget);
    expect(tester.takeException(), isNull);
    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets('추천 설정 최초 로드 중 언어 변경도 저장된 회원 선택 복원', (tester) async {
    final auth = _Preferences();
    await tester.pumpWidget(
      LocalizedMaterialApp(
        home: RecommendationListSettingsScreen(
          foodRepository: _Foods(),
          authRepository: auth,
        ),
      ),
    );
    await tester.pump();
    await AppLanguageController.instance.select('ja');
    await tester.pumpAndSettle();
    expect(
      tester.widget<FilterChip>(find.widgetWithText(FilterChip, '中国')).selected,
      isTrue,
    );
    auth.pending.complete(
      const MemberRecommendationPreferences(
        cuisineTypeCodes: [],
        categoryCodes: [],
      ),
    );
    await tester.pumpAndSettle();
    expect(
      tester.widget<FilterChip>(find.widgetWithText(FilterChip, '中国')).selected,
      isTrue,
    );
    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets('추천 설정의 미저장 선택은 옵션 라벨 언어 변경에도 유지', (tester) async {
    final auth = _Preferences()..calls = 1;
    await tester.pumpWidget(
      LocalizedMaterialApp(
        home: RecommendationListSettingsScreen(
          foodRepository: _Foods(),
          authRepository: auth,
        ),
      ),
    );
    await tester.pumpAndSettle();
    await tester.tap(find.widgetWithText(FilterChip, '중국'));
    await tester.pumpAndSettle();
    await AppLanguageController.instance.select('ja');
    await tester.pumpAndSettle();
    expect(
      tester.widget<FilterChip>(find.widgetWithText(FilterChip, '中国')).selected,
      isFalse,
    );
    expect(auth.calls, 2);
    await tester.pumpWidget(const SizedBox.shrink());
  });
}

FoodItem _food(String language, {String id = '1'}) => FoodItem(
  id: id,
  name: language == 'ja' ? '日本語の料理' : '한국어 음식',
  cuisineType: '',
  shortDescription: '',
  description: '',
  imageUrl: '',
  tags: const [],
  videos: const [],
);

class _Foods extends TestFoodRepository {
  bool failJapaneseDetail = false;
  int likesRequests = 0;
  String get language => AppLanguageController.instance.languageCode;

  @override
  Future<List<FoodItem>> getRecommendedFoods({
    RecommendationFilter filter = const RecommendationFilter(),
  }) async => [_food(language)];

  @override
  Future<FoodItem> getFoodDetail(FoodItem food) async {
    if (language == 'ja' && failJapaneseDetail) throw StateError('offline');
    return _food(language, id: food.id);
  }

  @override
  Future<List<FoodItem>> getLikedFoods() async {
    likesRequests++;
    return [
      _food(language),
      _food(language, id: '2'),
      _food(language, id: '3'),
    ];
  }

  @override
  Future<RecommendationPreferences> getRecommendationPreferences() async =>
      RecommendationPreferences(
        cuisineTypes: [
          RecommendationOption(
            code: 'CN',
            name: language == 'ja' ? '中国' : '중국',
          ),
        ],
        categories: const [],
      );
}

class _Preferences extends MockAuthRepository {
  final pending = Completer<MemberRecommendationPreferences>();
  int calls = 0;

  @override
  Future<MemberRecommendationPreferences> getRecommendationPreferences() =>
      calls++ == 0
      ? pending.future
      : Future.value(
          const MemberRecommendationPreferences(
            cuisineTypeCodes: ['CN'],
            categoryCodes: [],
          ),
        );
}

class _Updates implements ReleaseNotesRepository {
  final cursors = <String?>[];

  @override
  Future<ReleaseNotesPage> fetch({String? cursor}) async {
    cursors.add(cursor);
    return ReleaseNotesPage(
      items: [
        ReleaseNote(
          id: 1,
          title: AppLanguageController.instance.languageCode == 'ja'
              ? '日本語の更新'
              : '한국어 업데이트',
          publishedAt: DateTime.utc(2026),
          changes: const [],
        ),
      ],
      nextCursor: 'next',
    );
  }
}

class _Consents extends MockAuthRepository {
  @override
  Future<List<OptionalConsent>> getOptionalConsents() async => [
    OptionalConsent(
      documentId: 'history',
      type: ConsentType.historyUsage,
      version: '1',
      title: AppLanguageController.instance.languageCode == 'ja'
          ? '日本語の同意'
          : '한국어 동의',
      contentUrl: Uri.parse('https://example.test/document'),
      effectiveAt: DateTime.utc(2026),
      agreed: true,
      decidedAt: DateTime.utc(2026),
    ),
  ];
}
