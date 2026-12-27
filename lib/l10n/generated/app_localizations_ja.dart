// ignore: unused_import
import 'package:intl/intl.dart' as intl;
import 'app_localizations.dart';

// ignore_for_file: type=lint

/// The translations for Japanese (`ja`).
class AppLocalizationsJa extends AppLocalizations {
  AppLocalizationsJa([String locale = 'ja']) : super(locale);

  @override
  String get appTitle => 'メチュリ';

  @override
  String get recommendationLabel => 'おすすめ料理';

  @override
  String get deviceStorageFailed => '端末の認証情報を安全に保存できません。もう一度お試しください。';

  @override
  String get appStartFailed => 'アプリを起動できません。しばらくしてからもう一度お試しください。';

  @override
  String get configurationFailed => 'アプリの設定を確認できません。管理者にお問い合わせください。';

  @override
  String get launchImageLabel => 'メチュリ、料理おすすめリスト';

  @override
  String get requestFailed => '操作を完了できませんでした。しばらくしてからもう一度お試しください。';

  @override
  String get sessionRestoreFailed => 'ログイン状態を復元できません。';

  @override
  String get loginFailed => 'ログインできませんでした。しばらくしてからもう一度お試しください。';

  @override
  String get historyConsentUpdateFailed => '履歴利用の同意を変更できませんでした。';

  @override
  String get historyConsentLoadFailed =>
      '履歴利用の同意を読み込めませんでした。しばらくしてからもう一度お試しください。';

  @override
  String get consentDocumentsFailed => '個人情報の同意文書を読み込めませんでした。';

  @override
  String get consentDocumentsRetry => '同意文書を読み込めませんでした。しばらくしてからもう一度お試しください。';

  @override
  String get requiredDocumentsFailed => '必須文書を読み込めませんでした。';

  @override
  String get requiredDocumentsRetry => '必須文書を読み込めませんでした。しばらくしてからもう一度お試しください。';

  @override
  String get requiredConsentSaveFailed => '必須の同意を保存できませんでした。';

  @override
  String get optionalConsentsFailed => '任意の同意を読み込めませんでした。';

  @override
  String get optionalConsentsRetry => '任意の同意を読み込めませんでした。しばらくしてからもう一度お試しください。';

  @override
  String get optionalConsentUpdateFailed => '任意の同意を変更できませんでした。';

  @override
  String get requestFailedShort => '操作を完了できませんでした。';

  @override
  String get profileUpdateRequestFailed => 'プロフィールの変更に失敗しました。';

  @override
  String get profileUpdateRetry => 'プロフィールを変更できませんでした。しばらくしてからもう一度お試しください。';

  @override
  String get profileLoadFailed => 'プロフィールを読み込めませんでした。';

  @override
  String get profileLoadRetry => 'プロフィールを読み込めませんでした。しばらくしてからもう一度お試しください。';

  @override
  String get accountDeletionFailed => 'アカウントの削除に失敗しました。';

  @override
  String get loginRequiredAgain => '再ログインが必要です。ログインしてからご利用ください。';

  @override
  String retryMessage(String value1) {
    return '$value1 しばらくしてからもう一度お試しください。';
  }

  @override
  String get consentLoadRetry => '同意情報を読み込めませんでした。しばらくしてからもう一度お試しください。';

  @override
  String get preferencesLoadFailed => 'おすすめ設定を読み込めませんでした。しばらくしてからもう一度お試しください。';

  @override
  String get loginStorageFailed => 'ログイン情報を安全に保存できません。';

  @override
  String get recommendationsLoadFailed =>
      'おすすめ料理を読み込めませんでした。しばらくしてからもう一度お試しください。';

  @override
  String get recommendationsConnectionFailed =>
      'おすすめ料理を読み込めませんでした。接続を確認するか、しばらくしてからもう一度お試しください。';

  @override
  String get recommendationSelectionFailed =>
      'おすすめの選択履歴を保存できませんでした。しばらくしてからもう一度お試しください。';

  @override
  String get searchResultsFailed => '検索結果を読み込めませんでした。しばらくしてからもう一度お試しください。';

  @override
  String get searchCountFailed => '検索対象の件数を読み込めませんでした。しばらくしてからもう一度お試しください。';

  @override
  String get searchHistoryFailed => '検索履歴を保存できませんでした。しばらくしてからもう一度お試しください。';

  @override
  String get searchSelectionFailed =>
      '検索結果の選択履歴を保存できませんでした。しばらくしてからもう一度お試しください。';

  @override
  String get searchOptionsFailed => '検索条件を読み込めませんでした。しばらくしてからもう一度お試しください。';

  @override
  String get foodDetailFailed => '料理の詳細を読み込めませんでした。しばらくしてからもう一度お試しください。';

  @override
  String get likedFoodsFailed => 'お気に入りの料理を読み込めませんでした。しばらくしてからもう一度お試しください。';

  @override
  String get likeSaveFailed => 'お気に入りを保存できませんでした。しばらくしてからもう一度お試しください。';

  @override
  String get likeRemoveFailed => 'お気に入りを解除できませんでした。しばらくしてからもう一度お試しください。';

  @override
  String get videosLoadFailed => '動画を読み込めませんでした。しばらくしてからもう一度お試しください。';

  @override
  String providerNotSupported(String value1) {
    return '$value1でのログインはまだ対応していません。';
  }

  @override
  String get appleUnavailable => 'この端末ではAppleでログインできません。';

  @override
  String get appleLoginRetry => 'Appleでログインできませんでした。しばらくしてからもう一度お試しください。';

  @override
  String get appleLoginFailed => 'Appleでのログインに失敗しました。もう一度お試しください。';

  @override
  String get appleGoogleConsentUnsupported =>
      'AppleアカウントにはGoogleプロフィールの同意を適用できません。';

  @override
  String get appleAuthenticationFailed =>
      'Appleアカウントを認証できませんでした。アカウントの状態を確認してからもう一度お試しください。';

  @override
  String get appleResponseFailed => 'Appleのログイン応答を確認できませんでした。もう一度お試しください。';

  @override
  String get appleRequestFailed => 'Appleのログイン要求を処理できませんでした。アプリを開き直してお試しください。';

  @override
  String get tenThousandUnit => '万';

  @override
  String get thousandUnit => '千';

  @override
  String get loginCancelled => 'ログインがキャンセルされました。';

  @override
  String get serviceTerms => 'サービス利用規約';

  @override
  String get privacyPolicy => 'プライバシーポリシー';

  @override
  String get historyUsage => '検索・行動履歴の利用';

  @override
  String get googleUnavailable => 'この端末ではGoogleでログインできません。';

  @override
  String get googleLoginRetry => 'Googleでログインできませんでした。しばらくしてからもう一度お試しください。';

  @override
  String get googleAccountCheckRequired =>
      'Googleアカウントの確認が必要です。再ログインしてからお試しください。';

  @override
  String get googleProfileCancelled => 'Googleプロフィールの提供がキャンセルされました。';

  @override
  String get googleProfilePermissionFailed => 'Googleプロフィールの権限を確認できませんでした。';

  @override
  String get googleProfileFailed => 'Googleプロフィールを読み込めませんでした。';

  @override
  String get googleProfileRetry =>
      'Googleプロフィールを読み込めませんでした。しばらくしてからもう一度お試しください。';

  @override
  String get member => '会員';

  @override
  String get sortLatest => '新着順';

  @override
  String get sortLikes => '高評価順';

  @override
  String get sortViews => '再生回数順';

  @override
  String get releaseApp => 'アプリ';

  @override
  String get releaseServer => 'サーバー';

  @override
  String get releaseFood => '料理';

  @override
  String get releaseChange => '変更';

  @override
  String get preferencesTutorial => '好みに合ったおすすめリストを作ってみましょう';

  @override
  String get preferencesTutorialInstruction =>
      '料理の種類とカテゴリーを選び、下の保存ボタンを押してください。';

  @override
  String get recommendationSettings => 'おすすめリストの設定';

  @override
  String get preferredCuisines => 'おすすめする料理の種類';

  @override
  String get preferredCategories => 'おすすめする料理のカテゴリー';

  @override
  String get preferencesSaveFailed => 'おすすめ設定を保存できませんでした。しばらくしてからもう一度お試しください。';

  @override
  String get saving => '保存中';

  @override
  String get save => '保存';

  @override
  String get retry => '再試行';

  @override
  String get noVideos => '登録されている動画がありません。';

  @override
  String get videoOriginalLanguageNotice => '動画のタイトル・音声は元の言語のままです。';

  @override
  String get videoOpenFailed => '動画を開けません。';

  @override
  String get recipePreparing => 'レシピを準備中です。';

  @override
  String foodRecipeTitle(String value1) {
    return '$value1のAIかんたんレシピ';
  }

  @override
  String minutes(String value1) {
    return '$value1分';
  }

  @override
  String get ingredients => '材料';

  @override
  String get recipeSteps => '作り方';

  @override
  String get difficultyEasy => 'かんたん';

  @override
  String get difficultyMedium => 'ふつう';

  @override
  String get difficultyHard => '難しい';

  @override
  String get detailTabTutorial => '詳細タブをタップしてみましょう';

  @override
  String get likeTutorial => 'ハートを押して気に入った料理を保存してみましょう';

  @override
  String get detailTabInstruction => '動画かAIかんたんレシピのタブを選んでください。';

  @override
  String get loginTutorialInstruction => 'ログインが必要な場合は、ログインの案内が表示されます。';

  @override
  String get back => '戻る';

  @override
  String get likeUpdateFailed => 'お気に入りを変更できませんでした。しばらくしてからもう一度お試しください。';

  @override
  String get foodLike => 'お気に入りの料理';

  @override
  String get description => '説明';

  @override
  String get videos => '動画';

  @override
  String get aiRecipe => 'AIかんたんレシピ';

  @override
  String get releaseNotes => '更新履歴';

  @override
  String currentVersion(String value1) {
    return '現在のアプリバージョン $value1';
  }

  @override
  String get releaseNotesFailed => '更新履歴を読み込めませんでした。しばらくしてからもう一度お試しください。';

  @override
  String get noReleaseNotes => '更新履歴はまだありません。';

  @override
  String get moreReleaseNotes => '以前の更新を見る';

  @override
  String get serviceUpdate => 'サービス更新';

  @override
  String releaseDate(String value1, String value2) {
    return '公開日 $value1\n$value2';
  }

  @override
  String get chooseSearchConditions => '検索条件を選んでください。';

  @override
  String get countLoading => '検索対象を確認中…';

  @override
  String get countUnavailable => '検索対象の件数を読み込めませんでした。';

  @override
  String matchingCount(String value1) {
    return '検索対象 $value1件';
  }

  @override
  String selectLabel(String value1) {
    return '$value1を選択';
  }

  @override
  String get close => '閉じる';

  @override
  String get retryCount => '件数を再確認';

  @override
  String get selectionDone => '選択完了';

  @override
  String get cuisineType => '料理の種類';

  @override
  String get category => 'カテゴリー';

  @override
  String get tags => 'タグ';

  @override
  String get searchWithConditions => 'この条件で検索';

  @override
  String searchFoodCount(String value1) {
    return '$value1件の料理を検索';
  }

  @override
  String get foodNameHint => '料理名を入力してください。';

  @override
  String get noSearchResults => '検索結果がありません。';

  @override
  String get settingsTutorial => 'おすすめリストの設定を押してください';

  @override
  String get settingsTutorialInstruction => '料理の種類とカテゴリーを好みに合わせて選べます。';

  @override
  String get settings => '設定';

  @override
  String get privacySettings => '個人情報・同意の管理';

  @override
  String get privacySettingsDescription => '任意の同意状況と文書の全文を確認できます。';

  @override
  String get deleteAccount => 'アカウント削除';

  @override
  String get deleteAccountConfirmation => 'アカウントと関連データが削除されます。続けますか？';

  @override
  String get cancel => 'キャンセル';

  @override
  String get delete => '削除';

  @override
  String get rouletteTutorial => 'お気に入りの料理でルーレットを回してみましょう';

  @override
  String get rouletteTutorialInstruction => 'ルーレットを押して抽選画面へ進んでください。';

  @override
  String get likedFoods => 'お気に入りの料理';

  @override
  String get removeAll => 'すべて削除';

  @override
  String get addMoreLikedFoods => 'お気に入りの料理を追加してください';

  @override
  String get rouletteMinimumDescription => 'ルーレットにはお気に入りの料理が2件以上必要です。';

  @override
  String get confirm => '確認';

  @override
  String get removeConfirmation => '本当に削除しますか？';

  @override
  String get rouletteTitle => 'お気に入りルーレット';

  @override
  String rouletteCandidateCount(String value1) {
    return '$value1件の料理から1つ選びます';
  }

  @override
  String get rouletteMinimum => 'お気に入りの料理が2件以上必要です';

  @override
  String get noLikedFoods => 'お気に入りの料理がありません。';

  @override
  String get addLikedFoodsHint => '料理の詳細画面でハートを押して追加しましょう。';

  @override
  String get likedFoodsUnavailable => 'お気に入りの料理を読み込めません。';

  @override
  String get menuSettingsTutorial => '設定ボタンを押してください';

  @override
  String get menuSettingsInstruction => 'おすすめリストの設定に移動します。';

  @override
  String get menu => 'メニュー';

  @override
  String get crashTest => 'Crashlyticsテスト';

  @override
  String get logout => 'ログアウト';

  @override
  String get crashTestConfirmation =>
      'テスト用のクラッシュでアプリを強制終了します。同意状況と送信条件に応じて、次回起動時にレポートを送信または破棄します。続けますか？';

  @override
  String get forceQuit => '強制終了';

  @override
  String get likedFoodsTutorial => 'お気に入りの料理はここで確認できます';

  @override
  String get likedFoodsTutorialInstruction => 'ハートを押してお気に入りを見てみましょう。';

  @override
  String get menuTutorial => 'メニューアイコンを押してください';

  @override
  String get menuTutorialInstruction => 'おすすめリストを設定しましょう。';

  @override
  String get loginBenefits => 'ログインすると使える機能';

  @override
  String get rouletteBenefits => 'お気に入りの料理でルーレットを回して、今日食べる料理を選びましょう。';

  @override
  String get loginSignup => 'ログイン・新規登録';

  @override
  String get maybeLater => 'あとで';

  @override
  String get swipeHint => '左右にスワイプして別の料理を見る';

  @override
  String get noRecommendation => 'おすすめ料理の情報がありません。';

  @override
  String get recommendationsUnavailable => 'おすすめ料理を読み込めません';

  @override
  String get refreshRecommendations => '新しいおすすめを見る';

  @override
  String get recommendationsRefreshing => 'おすすめリストを更新中';

  @override
  String get optionalConsentTitle => '任意項目への同意';

  @override
  String get serviceDocuments => 'サービス利用文書の確認';

  @override
  String get reviewDocuments => 'サービス利用のためご確認ください';

  @override
  String get optionalConsentExplanation =>
      '任意項目に同意しなくても基本サービスをご利用いただけます。設定の「個人情報・同意の管理」からいつでも同意を撤回できます。';

  @override
  String get agreeAll => 'すべて確認して同意';

  @override
  String get continueAfterReview => '確認して続ける';

  @override
  String get optionalDocumentsUnavailable => '現在の任意の同意文書を読み込めません。';

  @override
  String get requiredDocumentsUnavailable => '現在の必須文書を読み込めません。';

  @override
  String optionalDocumentLabel(String value1) {
    return '[任意] $value1';
  }

  @override
  String requiredReviewLabel(String value1) {
    return '[必須確認] $value1';
  }

  @override
  String requiredConsentLabel(String value1) {
    return '[必須同意] $value1';
  }

  @override
  String get documentOpenFailed => '文書の全文を開けません。';

  @override
  String get readFullDocument => '全文を見る';

  @override
  String get requiredReconsentTitle => '重要な規約変更のお知らせ';

  @override
  String get requiredReconsentInstruction => 'ご利用を続けるには変更内容をご確認ください';

  @override
  String get requiredReconsentExplanation =>
      '重要な必須文書が変更されました。同意しない場合はログアウトしますが、アカウントは削除されません。';

  @override
  String get agreeAndContinue => '同意して続ける';

  @override
  String reviewLatestDocument(String value1) {
    return '$value1 最新の文書をもう一度ご確認ください。';
  }

  @override
  String get optionalConsent => '任意の同意';

  @override
  String get optionalConsentNotice => '任意の同意を拒否・撤回しても基本サービスをご利用いただけます。';

  @override
  String get privacySettingsFailed =>
      '個人情報の同意設定を読み込めませんでした。しばらくしてからもう一度お試しください。';

  @override
  String get agree => '同意';

  @override
  String withdrawItemConfirmation(String value1) {
    return '$value1を撤回しますか？';
  }

  @override
  String withdrawConsentConfirmation(String value1) {
    return '$value1への同意を撤回しますか？';
  }

  @override
  String get withdrawHistoryExplanation =>
      '撤回すると検索履歴と好みのデータを削除し、共通のおすすめに切り替わります。';

  @override
  String get withdrawOptionalExplanation => '任意の同意を撤回しても基本サービスは引き続きご利用いただけます。';

  @override
  String get withdrawConsent => '同意を撤回';

  @override
  String get privacySettingsUpdateFailed =>
      '個人情報の同意設定を変更できませんでした。しばらくしてからもう一度お試しください。';

  @override
  String lastUpdated(String value1) {
    return '最終改定日 $value1';
  }

  @override
  String documentAccessibilityLabel(String value1) {
    return '$value1の全文を見る';
  }

  @override
  String get noOptionalConsent => '現在変更できる任意の同意はありません。';

  @override
  String get restoring => '復元中...';

  @override
  String get rouletteCandidatesInvalid => 'ルーレットの候補は2件以上必要です。';

  @override
  String get spinTutorial => 'ルーレットを回すボタンを押してみましょう';

  @override
  String get spinTutorialInstruction => 'お気に入りの料理からメチュリが1つ選びます。';

  @override
  String rouletteCandidates(String value1) {
    return 'ルーレット候補: $value1';
  }

  @override
  String get spinHint => 'ルーレットを回して今日の料理を決めましょう';

  @override
  String foodDetailLabel(String value1) {
    return '$value1の詳細を見る';
  }

  @override
  String get spin => 'ルーレットを回す';

  @override
  String get spinAgain => 'もう一度回す';

  @override
  String get swipeTutorial => 'カードを左右にスワイプしてみましょう';

  @override
  String get swipeTutorialInstruction => '実際にスワイプすると次の案内へ進みます。';

  @override
  String get cardTapTutorial => 'おすすめのカードを押してみましょう';

  @override
  String get cardTapTutorialInstruction => '料理の情報やレシピを確認できます。';

  @override
  String get searchTutorial => '検索ボタンから料理を探してみましょう';

  @override
  String get searchTutorialInstruction => '右上の検索アイコンを押してください。';

  @override
  String get loginFailedShort => 'ログインできませんでした';

  @override
  String get optionalConsentSaveFailed => '任意の同意状況を保存できませんでした。設定からもう一度お試しください。';

  @override
  String get versionCheckFailed => 'アプリのバージョンを確認できません。接続を確認してからもう一度お試しください。';

  @override
  String get versionPolicyMissingDebug =>
      'バージョンポリシーAPIが見つかりません（HTTP 404）。新しいBackendを実行またはデプロイしてからお試しください。';

  @override
  String get versionServiceUnavailable =>
      'バージョン確認サービスを利用できません。しばらくしてからもう一度お試しください。';

  @override
  String videoStatistics(String value1, String value2) {
    return '高評価 $value1・再生回数 $value2';
  }

  @override
  String get skip => 'スキップ';

  @override
  String get storeOpenFailed => 'ストアを開けません。しばらくしてからもう一度お試しください。';

  @override
  String requiredUpdateMessage(String value1) {
    return 'サービスを安心してご利用いただくため、最新バージョン $value1 に更新してください。';
  }

  @override
  String optionalUpdateMessage(String value1) {
    return '最新バージョン $value1 に更新して、新しい機能や改善をご利用ください。';
  }

  @override
  String get later => 'あとで';

  @override
  String get openingStore => 'ストアを開いています…';

  @override
  String get update => '更新';

  @override
  String get checkUpdate => '更新を確認';

  @override
  String get updateRequired => '更新が必要です';

  @override
  String get updateAvailable => '新しいバージョンがあります';

  @override
  String get tapImageHint => '画像を押すと詳細を確認できます';

  @override
  String get loginRequired => 'ログインが必要です';

  @override
  String get loginNoticePrefix => 'ログインすると、';

  @override
  String get loginTermsTitle => 'メチュリ利用規約';

  @override
  String get loginNoticeConjunction => 'に同意し、';

  @override
  String get loginNoticeSuffix => 'を確認したものとみなされます。';

  @override
  String providerLoginProgress(String value1) {
    return '$value1でログインしています。';
  }

  @override
  String get continueAsGuest => 'ゲストで続ける';

  @override
  String get noRequiredDocuments => '現在の必須確認文書がありません。';

  @override
  String get termsAndPrivacyDocuments => '規約・プライバシー文書';

  @override
  String get documentsFailed => '同意文書を読み込めませんでした。';

  @override
  String documentMetadata(String value1, String value2, String value3) {
    return '最終改定日 $value1年$value2月$value3日';
  }

  @override
  String continueWithProvider(String value1) {
    return '$value1で続ける';
  }

  @override
  String get foodSearch => '料理を検索';

  @override
  String get appLogo => 'アプリのロゴ';

  @override
  String selectedCount(String value1) {
    return '$value1件選択済み';
  }

  @override
  String get login => 'ログイン';

  @override
  String get profileMenu => 'プロフィールメニュー';

  @override
  String get languageLabel => '言語';

  @override
  String get systemLanguage => 'システム設定に従う';

  @override
  String get languageSaveFailed => '言語設定を保存できませんでした。もう一度お試しください。';

  @override
  String get languageLoadFailed => '言語設定を読み込めませんでした。もう一度お試しください。';

  @override
  String get japaneseContentUnavailable =>
      '日本語でのサービスは現在準備中です。しばらくしてからもう一度お試しください。';

  @override
  String get japaneseRecipeUnavailable => '日本語のレシピはまだ提供されていません。';

  @override
  String get japaneseVideosUnavailable => '日本語の動画はまだ提供されていません。';

  @override
  String get responseLanguageMismatch => '選択した言語のデータを取得できませんでした。もう一度お試しください。';

  @override
  String get languageRequestExpired => '言語が変更されました。もう一度読み込んでください。';
}
