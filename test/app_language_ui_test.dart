import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:recommend_food_app/app/app_language_bootstrap.dart';
import 'package:recommend_food_app/data/mock_foods.dart';
import 'package:recommend_food_app/l10n/l10n.dart';
import 'package:recommend_food_app/models/consent_document.dart';
import 'package:recommend_food_app/models/consent_type.dart';
import 'package:recommend_food_app/models/privacy_consent_selection.dart';
import 'package:recommend_food_app/models/food_item.dart';
import 'package:recommend_food_app/models/food_search_filter.dart';
import 'package:recommend_food_app/models/food_search_options.dart';
import 'package:recommend_food_app/models/food_search_record.dart';
import 'package:recommend_food_app/models/user_profile.dart';
import 'package:recommend_food_app/models/app_client_metadata.dart';
import 'package:recommend_food_app/models/sort_option.dart';
import 'package:recommend_food_app/models/mukbang_video.dart';
import 'package:recommend_food_app/models/ai_recipe.dart';
import 'package:recommend_food_app/repositories/food_search_history_repository.dart';
import 'package:recommend_food_app/repositories/mock_auth_repository.dart';
import 'package:recommend_food_app/screens/food_search_screen.dart';
import 'package:recommend_food_app/screens/privacy_consent_screen.dart';
import 'package:recommend_food_app/screens/liked_foods_screen.dart';
import 'package:recommend_food_app/screens/required_reconsent_screen.dart';
import 'package:recommend_food_app/services/app_update_service.dart';
import 'package:recommend_food_app/services/app_language_controller.dart';
import 'package:recommend_food_app/widgets/language_selector.dart';
import 'package:recommend_food_app/widgets/localized_material_app.dart';
import 'package:recommend_food_app/widgets/app_version_gate.dart';
import 'package:recommend_food_app/widgets/login_prompt_sheet.dart';
import 'package:recommend_food_app/screens/tabs/recipe_tab.dart';
import 'package:recommend_food_app/screens/tabs/mukbang_videos_tab.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:shared_preferences_platform_interface/shared_preferences_async_platform_interface.dart';

import 'helpers/language_test_preferences.dart';
import 'helpers/test_food_repository.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();
  final store = LanguageTestPreferences();
  setUp(() async {
    SharedPreferencesAsyncPlatform.instance = store;
    store
      ..failRead = false
      ..failWrite = false
      ..failRemove = false
      ..pendingRead = null
      ..pendingWrite = null;
    await AppLanguageController.instance.select(null);
    await AppLanguageController.instance.initialize();
  });

  testWidgets('확인 완료한 동의 결과에 실제 일본어 전문 언어 보존', (tester) async {
    await AppLanguageController.instance.select('ja');
    PrivacyConsentSelection? selection;
    await tester.pumpWidget(
      LocalizedMaterialApp(
        home: Builder(
          builder: (context) => Scaffold(
            body: TextButton(
              onPressed: () async {
                selection = await Navigator.of(context)
                    .push<PrivacyConsentSelection>(
                      MaterialPageRoute(
                        builder: (_) => PrivacyConsentScreen(
                          consentRepository: _Documents(),
                        ),
                      ),
                    );
              },
              child: const Text('open'),
            ),
          ),
        ),
      ),
    );
    await tester.tap(find.text('open'));
    await tester.pumpAndSettle();
    await tester.tap(find.byType(Checkbox).first);
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const Key('continue-with-consents')));
    await tester.pumpAndSettle();
    expect(selection!.presentationLanguage, 'ja');
    expect(selection!.requiredDocumentIds, everyElement(startsWith('ja-')));
    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets('열린 로그인 문서 창은 언어 변경 시 닫고 새 언어로 다시 열기', (tester) async {
    final repository = _Documents();
    await tester.pumpWidget(
      LocalizedMaterialApp(
        home: Scaffold(
          body: LoginPromptSheet(
            onProviderPressed: (_) async => null,
            consentRepository: repository,
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const ValueKey('loginConsentDocumentsButton')));
    await tester.pumpAndSettle();
    expect(
      find.byKey(const ValueKey('loginConsentDocumentsSheet')),
      findsOneWidget,
    );
    await AppLanguageController.instance.select('ja');
    await tester.pumpAndSettle();
    expect(
      find.byKey(const ValueKey('loginConsentDocumentsSheet')),
      findsNothing,
    );
    await tester.tap(find.byKey(const ValueKey('loginConsentDocumentsButton')));
    await tester.pumpAndSettle();
    expect(find.textContaining('利用規約'), findsWidgets);
    expect(repository.languages, ['ko', 'ja']);
    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets('메뉴 언어 변경 후 Navigator·입력·회원 문맥 보존, 일본어 줄바꿈 정상', (tester) async {
    final input = TextEditingController();
    addTearDown(input.dispose);
    tester.view.physicalSize = const Size(320, 640);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    await tester.pumpWidget(
      LocalizedMaterialApp(
        home: Builder(
          builder: (context) => Scaffold(
            body: TextButton(
              onPressed: () => Navigator.of(context).push(
                MaterialPageRoute<void>(
                  builder: (context) => Scaffold(
                    appBar: AppBar(
                      title: Text(context.l10n.menu),
                      actions: const [LanguageSelector(compact: true)],
                    ),
                    body: Column(
                      children: [
                        const Text('member-id-preserved'),
                        TextField(controller: input),
                      ],
                    ),
                  ),
                ),
              ),
              child: const Text('open'),
            ),
          ),
        ),
      ),
    );
    await tester.tap(find.text('open'));
    await tester.pumpAndSettle();
    await tester.enterText(find.byType(TextField), 'ramen');
    await tester.tap(find.byKey(const ValueKey('languageSelector')));
    await tester.pumpAndSettle();
    expect(find.text('한국어'), findsOneWidget);
    expect(find.text('日本語'), findsOneWidget);
    await tester.tap(find.byKey(const ValueKey('language-ja')));
    await tester.pumpAndSettle();
    expect(find.text('メニュー'), findsOneWidget);
    expect(
      Theme.of(
        tester.element(find.text('メニュー')),
      ).textTheme.bodyMedium!.fontFamilyFallback!.first,
      'Hiragino Sans',
    );
    expect(find.byTooltip('言語'), findsOneWidget);
    expect(find.text('member-id-preserved'), findsOneWidget);
    expect(input.text, 'ramen');
    expect(find.byType(BackButton), findsOneWidget);
    expect(tester.takeException(), isNull);
    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets('저장 실패는 화면 언어·선택을 유지하고 재시도 안내', (tester) async {
    await tester.pumpWidget(
      const LocalizedMaterialApp(home: Scaffold(body: LanguageSelector())),
    );
    store.failWrite = true;
    await tester.tap(find.byKey(const ValueKey('languageSelector')));
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const ValueKey('language-ja')));
    await tester.pumpAndSettle();
    expect(AppLanguageController.instance.languageCode, 'ko');
    expect(AppLanguageController.instance.selectedLanguage, isNull);
    expect(find.text('언어 설정을 저장하지 못했어요. 다시 시도해 주세요.'), findsOneWidget);
    expect(find.byKey(const ValueKey('language-ja')), findsOneWidget);
    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets('초기 언어 읽기 전에는 정책·앱 자식을 생성하지 않고 저장 언어로 시작', (tester) async {
    await SharedPreferencesAsync().setString(
      AppLanguageController.preferenceKey,
      'ja',
    );
    store.pendingRead = Completer<void>();
    var builds = 0;
    await tester.pumpWidget(
      AppLanguageBootstrap(
        child: Builder(
          builder: (context) {
            builds++;
            return LocalizedMaterialApp(
              home: Builder(
                builder: (context) =>
                    Scaffold(body: Text(context.l10n.settings)),
              ),
            );
          },
        ),
      ),
    );
    await tester.pump();
    expect(builds, 0);
    expect(find.text('설정'), findsNothing);
    store.pendingRead!.complete();
    await tester.pumpAndSettle();
    expect(builds, 1);
    expect(find.text('設定'), findsOneWidget);
    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets('초기 언어 읽기 실패 시 자식 시작 차단 후 재시도', (tester) async {
    store.failRead = true;
    await tester.pumpWidget(
      const AppLanguageBootstrap(
        child: Directionality(
          textDirection: TextDirection.ltr,
          child: Text('ready'),
        ),
      ),
    );
    await tester.pumpAndSettle();
    expect(find.text('ready'), findsNothing);
    expect(find.text('언어 설정을 불러오지 못했어요. 다시 시도해 주세요.'), findsOneWidget);
    store.failRead = false;
    await tester.tap(find.text('다시 시도'));
    await tester.pumpAndSettle();
    expect(find.text('ready'), findsOneWidget);
    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets('동의 화면 언어 변경은 문서를 재조회하고 미제출 체크 초기화', (tester) async {
    final repository = _Documents();
    await tester.pumpWidget(
      LocalizedMaterialApp(
        home: PrivacyConsentScreen(consentRepository: repository),
      ),
    );
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const Key('all-consents')));
    await tester.pumpAndSettle();
    expect(
      tester
          .widget<FilledButton>(find.byKey(const Key('continue-with-consents')))
          .onPressed,
      isNotNull,
    );
    await AppLanguageController.instance.select('ja');
    await tester.pumpAndSettle();
    expect(find.textContaining('利用規約'), findsWidgets);
    expect(find.textContaining('한국어 약관'), findsNothing);
    expect(
      tester
          .widget<FilledButton>(find.byKey(const Key('continue-with-consents')))
          .onPressed,
      isNull,
    );
    expect(repository.languages, ['ko', 'ja']);
    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets('언어 변경은 입력을 유지하고 진행 중 검색 결과·검색 세션 폐기', (tester) async {
    final repository = _LateSearch();
    await tester.pumpWidget(
      LocalizedMaterialApp(
        home: FoodSearchScreen(
          foodRepository: repository,
          authRepository: const MockAuthRepository(),
          userProfile: const UserProfile.signedIn(),
          historyUsageConsented: true,
        ),
      ),
    );
    await tester.pumpAndSettle();
    await tester.enterText(find.byType(TextField), 'ramen');
    await tester.testTextInput.receiveAction(TextInputAction.search);
    await tester.pump();
    expect(repository.searches, 1);
    await AppLanguageController.instance.select('ja');
    await tester.pumpAndSettle();
    repository.pending.complete([mockFoods.first]);
    await tester.pumpAndSettle();
    expect(find.text(mockFoods.first.name), findsNothing);
    expect(
      find.byKey(const ValueKey('confirmFoodSearchButton')),
      findsOneWidget,
    );
    expect(find.textContaining('件の料理を検索'), findsOneWidget);
    expect(
      tester.widget<TextField>(find.byType(TextField)).controller!.text,
      'ramen',
    );
    expect(repository.records, 0);
    expect(repository.searches, 1);
    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets('유효 언어가 같은 수동 선택은 검색 옵션을 다시 조회하지 않음', (tester) async {
    final repository = _LateSearch();
    await tester.pumpWidget(
      LocalizedMaterialApp(
        home: FoodSearchScreen(
          foodRepository: repository,
          authRepository: const MockAuthRepository(),
          userProfile: const UserProfile.signedIn(),
        ),
      ),
    );
    await tester.pumpAndSettle();
    expect(repository.optionRequests, 1);
    await AppLanguageController.instance.select('ko');
    await tester.pumpAndSettle();
    expect(repository.optionRequests, 1);
    await AppLanguageController.instance.select('ja');
    await tester.pumpAndSettle();
    expect(repository.optionRequests, 2);
    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets('언어 변경은 열린 필터의 이전 라벨을 닫고 선택 코드를 유지', (tester) async {
    final repository = _LateSearch();
    await tester.pumpWidget(
      LocalizedMaterialApp(
        home: FoodSearchScreen(
          foodRepository: repository,
          authRepository: const MockAuthRepository(),
          userProfile: const UserProfile.signedIn(),
        ),
      ),
    );
    await tester.pumpAndSettle();
    await tester.tap(find.text('요리 유형 선택'));
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const ValueKey('filterOption-CN')));
    await tester.pumpAndSettle();
    await AppLanguageController.instance.select('ja');
    await tester.pumpAndSettle();
    expect(find.byKey(const ValueKey('filterOptionList')), findsNothing);
    await tester.tap(find.byKey(const ValueKey('searchOption-料理の種類')));
    await tester.pumpAndSettle();
    expect(
      tester
          .widget<CheckboxListTile>(
            find.byKey(const ValueKey('filterOption-CN')),
          )
          .value,
      isTrue,
    );
    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets('일본어 모드에서 원본 영상·일본어 레시피가 없으면 준비·빈 목록 안내', (tester) async {
    await AppLanguageController.instance.select('ja');
    tester.view.physicalSize = const Size(320, 640);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    const food = FoodItem(
      id: '1',
      name: '料理',
      cuisineType: '',
      shortDescription: '',
      description: '',
      imageUrl: '',
      tags: [],
      videos: [],
    );
    await tester.pumpWidget(
      const LocalizedMaterialApp(
        home: Scaffold(body: RecipeTab(food: food)),
      ),
    );
    expect(find.text('レシピを準備中です。'), findsOneWidget);
    expect(tester.takeException(), isNull);
    await tester.pumpWidget(
      LocalizedMaterialApp(
        home: Scaffold(
          body: MukbangVideosTab(
            videos: const [],
            selectedSortOption: SortOption.latest,
            isLoading: false,
            isLoadingMore: false,
            hasMore: false,
            onSortChanged: (_) {},
            onLoadMore: () {},
            onRetry: () {},
          ),
        ),
      ),
    );
    expect(find.text('登録されている動画がありません。'), findsOneWidget);
    expect(tester.takeException(), isNull);
    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets('일본어 화면에서 일본어 레시피와 한국 영상 원문을 표시', (tester) async {
    await AppLanguageController.instance.select('ja');
    const food = FoodItem(
      id: '1',
      name: '料理',
      cuisineType: '',
      shortDescription: '',
      description: '',
      imageUrl: '',
      tags: [],
      videos: [],
      aiRecipe: AiRecipe(
        summary: 'ご飯を混ぜるレシピ',
        serving: '1人分',
        cookingTimeMinutes: 5,
        difficulty: 'EASY',
        sourceType: 'CODEX_JSON',
        ingredients: [AiRecipeIngredient(name: 'ご飯', amount: '200g')],
        steps: ['ご飯を混ぜます。'],
      ),
    );
    await tester.pumpWidget(
      const LocalizedMaterialApp(
        home: Scaffold(body: RecipeTab(food: food)),
      ),
    );
    expect(find.text('ご飯を混ぜるレシピ'), findsOneWidget);
    expect(find.text('1人分'), findsOneWidget);
    expect(find.text('ご飯'), findsOneWidget);
    expect(tester.takeException(), isNull);
    await tester.pumpWidget(
      LocalizedMaterialApp(
        home: Scaffold(
          body: MukbangVideosTab(
            videos: const [
              MukbangVideo(
                title: '한국 먹방 제목',
                creator: '한국 채널',
                uploadedAgo: '1日前',
                likes: '1万',
                views: '2万',
                thumbnailUrl: '',
                videoUrl: 'https://www.youtube.com/watch?v=example',
              ),
            ],
            selectedSortOption: SortOption.latest,
            isLoading: false,
            isLoadingMore: false,
            hasMore: false,
            onSortChanged: (_) {},
            onLoadMore: () {},
            onRetry: () {},
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
    expect(find.text('한국 먹방 제목'), findsOneWidget);
    expect(find.textContaining('한국 채널'), findsOneWidget);
    expect(find.text('動画のタイトル・音声は元の言語のままです。'), findsOneWidget);
    expect(find.text('日本語の動画はまだ提供されていません。'), findsNothing);
    expect(tester.takeException(), isNull);
    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets('좋아요 언어 변경 뒤 늦은 이전 목록을 적용하지 않음', (tester) async {
    final repository = _LateLikes();
    await tester.pumpWidget(
      LocalizedMaterialApp(
        home: LikedFoodsScreen(
          foodRepository: repository,
          authRepository: const MockAuthRepository(),
          userProfile: const UserProfile.signedIn(),
        ),
      ),
    );
    await tester.pump();
    await AppLanguageController.instance.select('ja');
    await tester.pumpAndSettle();
    repository.pending.complete([mockFoods.first]);
    await tester.pumpAndSettle();
    expect(find.text(mockFoods.first.name), findsNothing);
    expect(repository.calls, 2);
    expect(tester.takeException(), isNull);
    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets('일본어 정책 미개방은 일본어 안내, 한국어 복귀 후 시작', (tester) async {
    await AppLanguageController.instance.select('ja');
    var starts = 0;
    await tester.pumpWidget(
      AppVersionGate(
        createService: () async => _LanguagePolicy(),
        builder: (_) {
          starts++;
          return const LocalizedMaterialApp(
            home: Scaffold(body: Text('started')),
          );
        },
      ),
    );
    await tester.pumpAndSettle();
    expect(find.text('日本語でのサービスは現在準備中です。しばらくしてからもう一度お試しください。'), findsOneWidget);
    expect(starts, 0);
    await AppLanguageController.instance.select('ko');
    await tester.pumpAndSettle();
    expect(starts, 1);
    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets('언어 전환 중 다른 기기에서 재동의 완료한 경우 서비스 진입 재개', (tester) async {
    final repository = _Documents();
    final documents = await repository.getConsentDocuments();
    var resumed = 0;
    await tester.pumpWidget(
      LocalizedMaterialApp(
        home: RequiredReconsentScreen(
          authRepository: repository,
          initialDocuments: documents,
          onCompleted: () async {
            resumed++;
          },
          onLogout: () async {},
        ),
      ),
    );
    await tester.pumpAndSettle();
    await AppLanguageController.instance.select('ja');
    await tester.pumpAndSettle();
    expect(resumed, 1);
    await tester.pumpWidget(const SizedBox.shrink());
  });
}

class _LanguagePolicy extends AppUpdateService {
  _LanguagePolicy()
    : super(
        metadata: const AppClientMetadata(platform: 'ios', version: '1.0.0'),
      );

  @override
  Future<AppUpdate?> checkForUpdate() async {
    if (AppLanguageController.instance.languageCode == 'ja') {
      throw const AppVersionPolicyException(503);
    }
    return null;
  }
}

class _LateLikes extends TestFoodRepository {
  final pending = Completer<List<FoodItem>>();
  var calls = 0;

  @override
  Future<List<FoodItem>> getLikedFoods() =>
      calls++ == 0 ? pending.future : Future.value([]);
}

class _Documents extends MockAuthRepository {
  final languages = <String>[];
  @override
  Future<List<ConsentDocument>> getConsentDocuments() async {
    final language = AppLanguageController.instance.languageCode;
    languages.add(language);
    return [
      for (final type in [
        ConsentType.serviceTerms,
        ConsentType.privacyProcessing,
      ])
        ConsentDocument(
          id: '$language-${type.id}',
          type: type,
          version: 'v1',
          title: language == 'ja' ? '利用規約 ${type.id}' : '한국어 약관 ${type.id}',
          required: true,
          effectiveAt: DateTime.utc(2026),
          contentUrl: Uri.parse('https://example.test/$language/${type.id}'),
        ),
    ];
  }
}

class _LateSearch extends TestFoodRepository
    implements FoodSearchHistoryRepository {
  final pending = Completer<List<FoodItem>>();
  int searches = 0;
  int records = 0;
  int optionRequests = 0;

  @override
  Future<FoodSearchOptions> getFoodSearchOptions() {
    optionRequests++;
    return super.getFoodSearchOptions();
  }

  @override
  Future<List<FoodItem>> searchFoods(FoodSearchFilter filter) {
    searches++;
    return pending.future;
  }

  @override
  Future<FoodSearchRecord> recordFoodSearch({
    required FoodSearchFilter filter,
    required int resultCount,
  }) async {
    records++;
    throw StateError('Old-language search must not be recorded');
  }

  @override
  Future<void> recordFoodSelection({
    required String searchSessionId,
    required String eventId,
    required String foodId,
    required int position,
  }) async {}
}
