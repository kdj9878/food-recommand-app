import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:intl/intl.dart' as intl;

import 'app_localizations_ja.dart';
import 'app_localizations_ko.dart';

// ignore_for_file: type=lint

/// Callers can lookup localized strings with an instance of AppLocalizations
/// returned by `AppLocalizations.of(context)`.
///
/// Applications need to include `AppLocalizations.delegate()` in their app's
/// `localizationDelegates` list, and the locales they support in the app's
/// `supportedLocales` list. For example:
///
/// ```dart
/// import 'generated/app_localizations.dart';
///
/// return MaterialApp(
///   localizationsDelegates: AppLocalizations.localizationsDelegates,
///   supportedLocales: AppLocalizations.supportedLocales,
///   home: MyApplicationHome(),
/// );
/// ```
///
/// ## Update pubspec.yaml
///
/// Please make sure to update your pubspec.yaml to include the following
/// packages:
///
/// ```yaml
/// dependencies:
///   # Internationalization support.
///   flutter_localizations:
///     sdk: flutter
///   intl: any # Use the pinned version from flutter_localizations
///
///   # Rest of dependencies
/// ```
///
/// ## iOS Applications
///
/// iOS applications define key application metadata, including supported
/// locales, in an Info.plist file that is built into the application bundle.
/// To configure the locales supported by your app, you’ll need to edit this
/// file.
///
/// First, open your project’s ios/Runner.xcworkspace Xcode workspace file.
/// Then, in the Project Navigator, open the Info.plist file under the Runner
/// project’s Runner folder.
///
/// Next, select the Information Property List item, select Add Item from the
/// Editor menu, then select Localizations from the pop-up menu.
///
/// Select and expand the newly-created Localizations item then, for each
/// locale your application supports, add a new item and select the locale
/// you wish to add from the pop-up menu in the Value field. This list should
/// be consistent with the languages listed in the AppLocalizations.supportedLocales
/// property.
abstract class AppLocalizations {
  AppLocalizations(String locale)
    : localeName = intl.Intl.canonicalizedLocale(locale.toString());

  final String localeName;

  static AppLocalizations? of(BuildContext context) {
    return Localizations.of<AppLocalizations>(context, AppLocalizations);
  }

  static const LocalizationsDelegate<AppLocalizations> delegate =
      _AppLocalizationsDelegate();

  /// A list of this localizations delegate along with the default localizations
  /// delegates.
  ///
  /// Returns a list of localizations delegates containing this delegate along with
  /// GlobalMaterialLocalizations.delegate, GlobalCupertinoLocalizations.delegate,
  /// and GlobalWidgetsLocalizations.delegate.
  ///
  /// Additional delegates can be added by appending to this list in
  /// MaterialApp. This list does not have to be used at all if a custom list
  /// of delegates is preferred or required.
  static const List<LocalizationsDelegate<dynamic>> localizationsDelegates =
      <LocalizationsDelegate<dynamic>>[
        delegate,
        GlobalMaterialLocalizations.delegate,
        GlobalCupertinoLocalizations.delegate,
        GlobalWidgetsLocalizations.delegate,
      ];

  /// A list of this localizations delegate's supported locales.
  static const List<Locale> supportedLocales = <Locale>[
    Locale('ja'),
    Locale('ko'),
  ];

  /// No description provided for @appTitle.
  ///
  /// In ko, this message translates to:
  /// **'메추리'**
  String get appTitle;

  /// No description provided for @recommendationLabel.
  ///
  /// In ko, this message translates to:
  /// **'추천 음식'**
  String get recommendationLabel;

  /// No description provided for @deviceStorageFailed.
  ///
  /// In ko, this message translates to:
  /// **'기기 인증 정보를 안전하게 저장할 수 없습니다. 다시 시도해 주세요.'**
  String get deviceStorageFailed;

  /// No description provided for @appStartFailed.
  ///
  /// In ko, this message translates to:
  /// **'앱을 시작할 수 없습니다. 잠시 후 다시 시도해 주세요.'**
  String get appStartFailed;

  /// No description provided for @configurationFailed.
  ///
  /// In ko, this message translates to:
  /// **'앱 설정을 확인할 수 없습니다. 관리자에게 문의해 주세요.'**
  String get configurationFailed;

  /// No description provided for @launchImageLabel.
  ///
  /// In ko, this message translates to:
  /// **'메추리, Menu Recommendation List'**
  String get launchImageLabel;

  /// No description provided for @requestFailed.
  ///
  /// In ko, this message translates to:
  /// **'요청을 완료하지 못했어요. 잠시 후 다시 시도해 주세요.'**
  String get requestFailed;

  /// No description provided for @sessionRestoreFailed.
  ///
  /// In ko, this message translates to:
  /// **'로그인 상태를 복원할 수 없습니다.'**
  String get sessionRestoreFailed;

  /// No description provided for @loginFailed.
  ///
  /// In ko, this message translates to:
  /// **'로그인을 완료하지 못했어요. 잠시 후 다시 시도해 주세요.'**
  String get loginFailed;

  /// No description provided for @historyConsentUpdateFailed.
  ///
  /// In ko, this message translates to:
  /// **'이력 활용 동의 상태를 변경하지 못했습니다.'**
  String get historyConsentUpdateFailed;

  /// No description provided for @historyConsentLoadFailed.
  ///
  /// In ko, this message translates to:
  /// **'이력 활용 동의 정보를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.'**
  String get historyConsentLoadFailed;

  /// No description provided for @consentDocumentsFailed.
  ///
  /// In ko, this message translates to:
  /// **'개인정보 동의 문서를 불러오지 못했습니다.'**
  String get consentDocumentsFailed;

  /// No description provided for @consentDocumentsRetry.
  ///
  /// In ko, this message translates to:
  /// **'동의 문서를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.'**
  String get consentDocumentsRetry;

  /// No description provided for @requiredDocumentsFailed.
  ///
  /// In ko, this message translates to:
  /// **'필수 동의 문서를 불러오지 못했습니다.'**
  String get requiredDocumentsFailed;

  /// No description provided for @requiredDocumentsRetry.
  ///
  /// In ko, this message translates to:
  /// **'필수 동의 문서를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.'**
  String get requiredDocumentsRetry;

  /// No description provided for @requiredConsentSaveFailed.
  ///
  /// In ko, this message translates to:
  /// **'필수 동의를 저장하지 못했습니다.'**
  String get requiredConsentSaveFailed;

  /// No description provided for @optionalConsentsFailed.
  ///
  /// In ko, this message translates to:
  /// **'개인정보 선택 동의를 불러오지 못했습니다.'**
  String get optionalConsentsFailed;

  /// No description provided for @optionalConsentsRetry.
  ///
  /// In ko, this message translates to:
  /// **'선택 동의 정보를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.'**
  String get optionalConsentsRetry;

  /// No description provided for @optionalConsentUpdateFailed.
  ///
  /// In ko, this message translates to:
  /// **'개인정보 선택 동의를 변경하지 못했습니다.'**
  String get optionalConsentUpdateFailed;

  /// No description provided for @requestFailedShort.
  ///
  /// In ko, this message translates to:
  /// **'요청을 완료하지 못했어요.'**
  String get requestFailedShort;

  /// No description provided for @profileUpdateRequestFailed.
  ///
  /// In ko, this message translates to:
  /// **'프로필 변경 요청에 실패했습니다.'**
  String get profileUpdateRequestFailed;

  /// No description provided for @profileUpdateRetry.
  ///
  /// In ko, this message translates to:
  /// **'프로필 변경을 완료하지 못했어요. 잠시 후 다시 시도해 주세요.'**
  String get profileUpdateRetry;

  /// No description provided for @profileLoadFailed.
  ///
  /// In ko, this message translates to:
  /// **'프로필 정보를 불러오지 못했습니다.'**
  String get profileLoadFailed;

  /// No description provided for @profileLoadRetry.
  ///
  /// In ko, this message translates to:
  /// **'프로필 정보를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.'**
  String get profileLoadRetry;

  /// No description provided for @accountDeletionFailed.
  ///
  /// In ko, this message translates to:
  /// **'회원 탈퇴 요청에 실패했습니다.'**
  String get accountDeletionFailed;

  /// No description provided for @loginRequiredAgain.
  ///
  /// In ko, this message translates to:
  /// **'다시 로그인이 필요해요. 로그인 후 이용해 주세요.'**
  String get loginRequiredAgain;

  /// No description provided for @retryMessage.
  ///
  /// In ko, this message translates to:
  /// **'{value1} 잠시 후 다시 시도해 주세요.'**
  String retryMessage(String value1);

  /// No description provided for @consentLoadRetry.
  ///
  /// In ko, this message translates to:
  /// **'동의 정보를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.'**
  String get consentLoadRetry;

  /// No description provided for @preferencesLoadFailed.
  ///
  /// In ko, this message translates to:
  /// **'추천 설정을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.'**
  String get preferencesLoadFailed;

  /// No description provided for @loginStorageFailed.
  ///
  /// In ko, this message translates to:
  /// **'로그인 정보를 안전하게 저장할 수 없습니다.'**
  String get loginStorageFailed;

  /// No description provided for @recommendationsLoadFailed.
  ///
  /// In ko, this message translates to:
  /// **'음식 추천을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.'**
  String get recommendationsLoadFailed;

  /// No description provided for @recommendationsConnectionFailed.
  ///
  /// In ko, this message translates to:
  /// **'음식 추천을 불러오지 못했어요. 인터넷 연결을 확인하거나 잠시 후 다시 시도해 주세요.'**
  String get recommendationsConnectionFailed;

  /// No description provided for @recommendationSelectionFailed.
  ///
  /// In ko, this message translates to:
  /// **'추천 선택 이력을 저장하지 못했어요. 잠시 후 다시 시도해 주세요.'**
  String get recommendationSelectionFailed;

  /// No description provided for @searchResultsFailed.
  ///
  /// In ko, this message translates to:
  /// **'검색 결과를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.'**
  String get searchResultsFailed;

  /// No description provided for @searchCountFailed.
  ///
  /// In ko, this message translates to:
  /// **'조회 대상 건수를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.'**
  String get searchCountFailed;

  /// No description provided for @searchHistoryFailed.
  ///
  /// In ko, this message translates to:
  /// **'검색 이력을 저장하지 못했어요. 잠시 후 다시 시도해 주세요.'**
  String get searchHistoryFailed;

  /// No description provided for @searchSelectionFailed.
  ///
  /// In ko, this message translates to:
  /// **'검색 선택 이력을 저장하지 못했어요. 잠시 후 다시 시도해 주세요.'**
  String get searchSelectionFailed;

  /// No description provided for @searchOptionsFailed.
  ///
  /// In ko, this message translates to:
  /// **'검색 조건을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.'**
  String get searchOptionsFailed;

  /// No description provided for @foodDetailFailed.
  ///
  /// In ko, this message translates to:
  /// **'음식 상세 정보를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.'**
  String get foodDetailFailed;

  /// No description provided for @likedFoodsFailed.
  ///
  /// In ko, this message translates to:
  /// **'좋아요 한 음식을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.'**
  String get likedFoodsFailed;

  /// No description provided for @likeSaveFailed.
  ///
  /// In ko, this message translates to:
  /// **'좋아요를 저장하지 못했어요. 잠시 후 다시 시도해 주세요.'**
  String get likeSaveFailed;

  /// No description provided for @likeRemoveFailed.
  ///
  /// In ko, this message translates to:
  /// **'좋아요를 해제하지 못했어요. 잠시 후 다시 시도해 주세요.'**
  String get likeRemoveFailed;

  /// No description provided for @videosLoadFailed.
  ///
  /// In ko, this message translates to:
  /// **'먹방 영상을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.'**
  String get videosLoadFailed;

  /// No description provided for @providerNotSupported.
  ///
  /// In ko, this message translates to:
  /// **'{value1} 로그인은 아직 지원하지 않습니다.'**
  String providerNotSupported(String value1);

  /// No description provided for @appleUnavailable.
  ///
  /// In ko, this message translates to:
  /// **'이 기기에서는 Apple 로그인을 사용할 수 없습니다.'**
  String get appleUnavailable;

  /// No description provided for @appleLoginRetry.
  ///
  /// In ko, this message translates to:
  /// **'Apple 로그인을 완료하지 못했어요. 잠시 후 다시 시도해 주세요.'**
  String get appleLoginRetry;

  /// No description provided for @appleLoginFailed.
  ///
  /// In ko, this message translates to:
  /// **'Apple 로그인에 실패했습니다. 다시 시도해 주세요.'**
  String get appleLoginFailed;

  /// No description provided for @appleGoogleConsentUnsupported.
  ///
  /// In ko, this message translates to:
  /// **'Apple 계정에는 Google 프로필 동의를 적용할 수 없습니다.'**
  String get appleGoogleConsentUnsupported;

  /// No description provided for @appleAuthenticationFailed.
  ///
  /// In ko, this message translates to:
  /// **'Apple 계정 인증에 실패했습니다. 계정 상태를 확인하고 다시 시도해 주세요.'**
  String get appleAuthenticationFailed;

  /// No description provided for @appleResponseFailed.
  ///
  /// In ko, this message translates to:
  /// **'Apple 로그인 응답을 확인하지 못했습니다. 다시 시도해 주세요.'**
  String get appleResponseFailed;

  /// No description provided for @appleRequestFailed.
  ///
  /// In ko, this message translates to:
  /// **'Apple 로그인 요청을 처리하지 못했습니다. 앱을 다시 연 뒤 시도해 주세요.'**
  String get appleRequestFailed;

  /// No description provided for @tenThousandUnit.
  ///
  /// In ko, this message translates to:
  /// **'만'**
  String get tenThousandUnit;

  /// No description provided for @thousandUnit.
  ///
  /// In ko, this message translates to:
  /// **'천'**
  String get thousandUnit;

  /// No description provided for @loginCancelled.
  ///
  /// In ko, this message translates to:
  /// **'로그인이 취소되었습니다.'**
  String get loginCancelled;

  /// No description provided for @serviceTerms.
  ///
  /// In ko, this message translates to:
  /// **'서비스 이용약관'**
  String get serviceTerms;

  /// No description provided for @privacyPolicy.
  ///
  /// In ko, this message translates to:
  /// **'개인정보 처리방침'**
  String get privacyPolicy;

  /// No description provided for @historyUsage.
  ///
  /// In ko, this message translates to:
  /// **'검색·행동 이력 활용'**
  String get historyUsage;

  /// No description provided for @googleUnavailable.
  ///
  /// In ko, this message translates to:
  /// **'이 기기에서는 Google 로그인을 사용할 수 없어요.'**
  String get googleUnavailable;

  /// No description provided for @googleLoginRetry.
  ///
  /// In ko, this message translates to:
  /// **'Google 로그인을 완료하지 못했어요. 잠시 후 다시 시도해 주세요.'**
  String get googleLoginRetry;

  /// No description provided for @googleAccountCheckRequired.
  ///
  /// In ko, this message translates to:
  /// **'Google 계정 확인이 필요합니다. 다시 로그인한 뒤 시도해 주세요.'**
  String get googleAccountCheckRequired;

  /// No description provided for @googleProfileCancelled.
  ///
  /// In ko, this message translates to:
  /// **'Google 프로필 정보 제공이 취소되었습니다.'**
  String get googleProfileCancelled;

  /// No description provided for @googleProfilePermissionFailed.
  ///
  /// In ko, this message translates to:
  /// **'Google 프로필 정보 권한을 확인하지 못했습니다.'**
  String get googleProfilePermissionFailed;

  /// No description provided for @googleProfileFailed.
  ///
  /// In ko, this message translates to:
  /// **'Google 프로필 정보를 불러오지 못했습니다.'**
  String get googleProfileFailed;

  /// No description provided for @googleProfileRetry.
  ///
  /// In ko, this message translates to:
  /// **'Google 프로필 정보를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.'**
  String get googleProfileRetry;

  /// No description provided for @member.
  ///
  /// In ko, this message translates to:
  /// **'회원'**
  String get member;

  /// No description provided for @sortLatest.
  ///
  /// In ko, this message translates to:
  /// **'최신순'**
  String get sortLatest;

  /// No description provided for @sortLikes.
  ///
  /// In ko, this message translates to:
  /// **'추천순'**
  String get sortLikes;

  /// No description provided for @sortViews.
  ///
  /// In ko, this message translates to:
  /// **'조회수순'**
  String get sortViews;

  /// No description provided for @releaseApp.
  ///
  /// In ko, this message translates to:
  /// **'앱'**
  String get releaseApp;

  /// No description provided for @releaseServer.
  ///
  /// In ko, this message translates to:
  /// **'서버'**
  String get releaseServer;

  /// No description provided for @releaseFood.
  ///
  /// In ko, this message translates to:
  /// **'음식'**
  String get releaseFood;

  /// No description provided for @releaseChange.
  ///
  /// In ko, this message translates to:
  /// **'변경'**
  String get releaseChange;

  /// No description provided for @preferencesTutorial.
  ///
  /// In ko, this message translates to:
  /// **'내 취향에 맞는 추천 음식 리스트를 만들어보세요'**
  String get preferencesTutorial;

  /// No description provided for @preferencesTutorialInstruction.
  ///
  /// In ko, this message translates to:
  /// **'요리 유형과 카테고리를 선택한 뒤 아래 저장 버튼을 눌러주세요.'**
  String get preferencesTutorialInstruction;

  /// No description provided for @recommendationSettings.
  ///
  /// In ko, this message translates to:
  /// **'추천 음식 리스트 설정'**
  String get recommendationSettings;

  /// No description provided for @preferredCuisines.
  ///
  /// In ko, this message translates to:
  /// **'추천받을 음식의 요리 유형'**
  String get preferredCuisines;

  /// No description provided for @preferredCategories.
  ///
  /// In ko, this message translates to:
  /// **'추천받을 음식의 카테고리'**
  String get preferredCategories;

  /// No description provided for @preferencesSaveFailed.
  ///
  /// In ko, this message translates to:
  /// **'추천 설정을 저장하지 못했어요. 잠시 후 다시 시도해 주세요.'**
  String get preferencesSaveFailed;

  /// No description provided for @saving.
  ///
  /// In ko, this message translates to:
  /// **'저장 중'**
  String get saving;

  /// No description provided for @save.
  ///
  /// In ko, this message translates to:
  /// **'저장'**
  String get save;

  /// No description provided for @retry.
  ///
  /// In ko, this message translates to:
  /// **'다시 시도'**
  String get retry;

  /// No description provided for @noVideos.
  ///
  /// In ko, this message translates to:
  /// **'등록된 먹방 영상이 없습니다.'**
  String get noVideos;

  /// No description provided for @videoOriginalLanguageNotice.
  ///
  /// In ko, this message translates to:
  /// **'영상 제목과 음성은 원문 언어로 제공됩니다.'**
  String get videoOriginalLanguageNotice;

  /// No description provided for @videoOpenFailed.
  ///
  /// In ko, this message translates to:
  /// **'영상을 열 수 없습니다.'**
  String get videoOpenFailed;

  /// No description provided for @recipePreparing.
  ///
  /// In ko, this message translates to:
  /// **'레시피를 준비 중입니다.'**
  String get recipePreparing;

  /// No description provided for @foodRecipeTitle.
  ///
  /// In ko, this message translates to:
  /// **'{value1} AI 간단 레시피'**
  String foodRecipeTitle(String value1);

  /// No description provided for @minutes.
  ///
  /// In ko, this message translates to:
  /// **'{value1}분'**
  String minutes(String value1);

  /// No description provided for @ingredients.
  ///
  /// In ko, this message translates to:
  /// **'필요한 재료'**
  String get ingredients;

  /// No description provided for @recipeSteps.
  ///
  /// In ko, this message translates to:
  /// **'간단한 레시피'**
  String get recipeSteps;

  /// No description provided for @difficultyEasy.
  ///
  /// In ko, this message translates to:
  /// **'쉬움'**
  String get difficultyEasy;

  /// No description provided for @difficultyMedium.
  ///
  /// In ko, this message translates to:
  /// **'보통'**
  String get difficultyMedium;

  /// No description provided for @difficultyHard.
  ///
  /// In ko, this message translates to:
  /// **'어려움'**
  String get difficultyHard;

  /// No description provided for @detailTabTutorial.
  ///
  /// In ko, this message translates to:
  /// **'상세 탭을 직접 눌러보세요'**
  String get detailTabTutorial;

  /// No description provided for @likeTutorial.
  ///
  /// In ko, this message translates to:
  /// **'하트를 눌러 마음에 드는 음식을 저장해보세요'**
  String get likeTutorial;

  /// No description provided for @detailTabInstruction.
  ///
  /// In ko, this message translates to:
  /// **'먹방 영상이나 AI 간단 레시피 탭을 선택해 주세요.'**
  String get detailTabInstruction;

  /// No description provided for @loginTutorialInstruction.
  ///
  /// In ko, this message translates to:
  /// **'로그인이 필요하면 기존 로그인 안내가 이어집니다.'**
  String get loginTutorialInstruction;

  /// No description provided for @back.
  ///
  /// In ko, this message translates to:
  /// **'뒤로가기'**
  String get back;

  /// No description provided for @likeUpdateFailed.
  ///
  /// In ko, this message translates to:
  /// **'좋아요를 변경하지 못했어요. 잠시 후 다시 시도해 주세요.'**
  String get likeUpdateFailed;

  /// No description provided for @foodLike.
  ///
  /// In ko, this message translates to:
  /// **'음식 좋아요'**
  String get foodLike;

  /// No description provided for @description.
  ///
  /// In ko, this message translates to:
  /// **'설명'**
  String get description;

  /// No description provided for @videos.
  ///
  /// In ko, this message translates to:
  /// **'먹방 영상'**
  String get videos;

  /// No description provided for @aiRecipe.
  ///
  /// In ko, this message translates to:
  /// **'AI 간단 레시피'**
  String get aiRecipe;

  /// No description provided for @releaseNotes.
  ///
  /// In ko, this message translates to:
  /// **'업데이트 내역'**
  String get releaseNotes;

  /// No description provided for @currentVersion.
  ///
  /// In ko, this message translates to:
  /// **'현재 앱 버전 {value1}'**
  String currentVersion(String value1);

  /// No description provided for @releaseNotesFailed.
  ///
  /// In ko, this message translates to:
  /// **'업데이트 내역을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.'**
  String get releaseNotesFailed;

  /// No description provided for @noReleaseNotes.
  ///
  /// In ko, this message translates to:
  /// **'아직 등록된 업데이트 내역이 없어요.'**
  String get noReleaseNotes;

  /// No description provided for @moreReleaseNotes.
  ///
  /// In ko, this message translates to:
  /// **'이전 업데이트 더 보기'**
  String get moreReleaseNotes;

  /// No description provided for @serviceUpdate.
  ///
  /// In ko, this message translates to:
  /// **'서비스 업데이트'**
  String get serviceUpdate;

  /// No description provided for @releaseDate.
  ///
  /// In ko, this message translates to:
  /// **'내역 공개일 {value1}\n{value2}'**
  String releaseDate(String value1, String value2);

  /// No description provided for @chooseSearchConditions.
  ///
  /// In ko, this message translates to:
  /// **'검색 조건을 선택해 주세요.'**
  String get chooseSearchConditions;

  /// No description provided for @countLoading.
  ///
  /// In ko, this message translates to:
  /// **'조회 대상 확인 중…'**
  String get countLoading;

  /// No description provided for @countUnavailable.
  ///
  /// In ko, this message translates to:
  /// **'조회 대상 건수를 불러오지 못했어요.'**
  String get countUnavailable;

  /// No description provided for @matchingCount.
  ///
  /// In ko, this message translates to:
  /// **'조회 대상 {value1}개'**
  String matchingCount(String value1);

  /// No description provided for @selectLabel.
  ///
  /// In ko, this message translates to:
  /// **'{value1} 선택'**
  String selectLabel(String value1);

  /// No description provided for @close.
  ///
  /// In ko, this message translates to:
  /// **'닫기'**
  String get close;

  /// No description provided for @retryCount.
  ///
  /// In ko, this message translates to:
  /// **'건수 다시 확인'**
  String get retryCount;

  /// No description provided for @selectionDone.
  ///
  /// In ko, this message translates to:
  /// **'선택 완료'**
  String get selectionDone;

  /// No description provided for @cuisineType.
  ///
  /// In ko, this message translates to:
  /// **'요리 유형'**
  String get cuisineType;

  /// No description provided for @category.
  ///
  /// In ko, this message translates to:
  /// **'카테고리'**
  String get category;

  /// No description provided for @tags.
  ///
  /// In ko, this message translates to:
  /// **'태그'**
  String get tags;

  /// No description provided for @searchWithConditions.
  ///
  /// In ko, this message translates to:
  /// **'이 조건으로 검색'**
  String get searchWithConditions;

  /// No description provided for @searchFoodCount.
  ///
  /// In ko, this message translates to:
  /// **'음식 {value1}개 검색'**
  String searchFoodCount(String value1);

  /// No description provided for @foodNameHint.
  ///
  /// In ko, this message translates to:
  /// **'음식 이름을 입력하세요.'**
  String get foodNameHint;

  /// No description provided for @noSearchResults.
  ///
  /// In ko, this message translates to:
  /// **'검색 결과가 없습니다.'**
  String get noSearchResults;

  /// No description provided for @settingsTutorial.
  ///
  /// In ko, this message translates to:
  /// **'추천 음식 리스트 설정을 눌러주세요'**
  String get settingsTutorial;

  /// No description provided for @settingsTutorialInstruction.
  ///
  /// In ko, this message translates to:
  /// **'요리 유형과 카테고리를 내 취향에 맞게 선택할 수 있어요.'**
  String get settingsTutorialInstruction;

  /// No description provided for @settings.
  ///
  /// In ko, this message translates to:
  /// **'설정'**
  String get settings;

  /// No description provided for @privacySettings.
  ///
  /// In ko, this message translates to:
  /// **'개인정보 및 동의 관리'**
  String get privacySettings;

  /// No description provided for @privacySettingsDescription.
  ///
  /// In ko, this message translates to:
  /// **'선택 동의 상태와 문서 전문을 확인합니다.'**
  String get privacySettingsDescription;

  /// No description provided for @deleteAccount.
  ///
  /// In ko, this message translates to:
  /// **'회원 탈퇴'**
  String get deleteAccount;

  /// No description provided for @deleteAccountConfirmation.
  ///
  /// In ko, this message translates to:
  /// **'탈퇴하면 계정과 관련 데이터가 삭제됩니다. 계속하시겠습니까?'**
  String get deleteAccountConfirmation;

  /// No description provided for @cancel.
  ///
  /// In ko, this message translates to:
  /// **'취소'**
  String get cancel;

  /// No description provided for @delete.
  ///
  /// In ko, this message translates to:
  /// **'탈퇴'**
  String get delete;

  /// No description provided for @rouletteTutorial.
  ///
  /// In ko, this message translates to:
  /// **'좋아요 음식으로 룰렛을 돌려보세요'**
  String get rouletteTutorial;

  /// No description provided for @rouletteTutorialInstruction.
  ///
  /// In ko, this message translates to:
  /// **'룰렛 영역을 눌러 실제 추첨 화면으로 이동해 주세요.'**
  String get rouletteTutorialInstruction;

  /// No description provided for @likedFoods.
  ///
  /// In ko, this message translates to:
  /// **'좋아요 한 음식'**
  String get likedFoods;

  /// No description provided for @removeAll.
  ///
  /// In ko, this message translates to:
  /// **'전체 삭제'**
  String get removeAll;

  /// No description provided for @addMoreLikedFoods.
  ///
  /// In ko, this message translates to:
  /// **'좋아요 한 음식을 더 추가해 주세요'**
  String get addMoreLikedFoods;

  /// No description provided for @rouletteMinimumDescription.
  ///
  /// In ko, this message translates to:
  /// **'룰렛을 돌리려면 좋아요 한 음식이 2개 이상 필요해요.'**
  String get rouletteMinimumDescription;

  /// No description provided for @confirm.
  ///
  /// In ko, this message translates to:
  /// **'확인'**
  String get confirm;

  /// No description provided for @removeConfirmation.
  ///
  /// In ko, this message translates to:
  /// **'정말로 삭제하시겠습니까?'**
  String get removeConfirmation;

  /// No description provided for @rouletteTitle.
  ///
  /// In ko, this message translates to:
  /// **'좋아요 음식 룰렛'**
  String get rouletteTitle;

  /// No description provided for @rouletteCandidateCount.
  ///
  /// In ko, this message translates to:
  /// **'{value1}개의 음식 중 하나를 골라드려요'**
  String rouletteCandidateCount(String value1);

  /// No description provided for @rouletteMinimum.
  ///
  /// In ko, this message translates to:
  /// **'좋아요 한 음식이 2개 이상 필요해요'**
  String get rouletteMinimum;

  /// No description provided for @noLikedFoods.
  ///
  /// In ko, this message translates to:
  /// **'좋아요 한 음식이 없습니다.'**
  String get noLikedFoods;

  /// No description provided for @addLikedFoodsHint.
  ///
  /// In ko, this message translates to:
  /// **'음식 상세 화면에서 하트를 눌러 추가해 보세요.'**
  String get addLikedFoodsHint;

  /// No description provided for @likedFoodsUnavailable.
  ///
  /// In ko, this message translates to:
  /// **'좋아요 한 음식을 불러올 수 없습니다.'**
  String get likedFoodsUnavailable;

  /// No description provided for @menuSettingsTutorial.
  ///
  /// In ko, this message translates to:
  /// **'설정 버튼을 눌러주세요'**
  String get menuSettingsTutorial;

  /// No description provided for @menuSettingsInstruction.
  ///
  /// In ko, this message translates to:
  /// **'추천 리스트 설정 메뉴로 이동합니다.'**
  String get menuSettingsInstruction;

  /// No description provided for @menu.
  ///
  /// In ko, this message translates to:
  /// **'메뉴'**
  String get menu;

  /// No description provided for @crashTest.
  ///
  /// In ko, this message translates to:
  /// **'Crashlytics 테스트'**
  String get crashTest;

  /// No description provided for @logout.
  ///
  /// In ko, this message translates to:
  /// **'로그아웃'**
  String get logout;

  /// No description provided for @crashTestConfirmation.
  ///
  /// In ko, this message translates to:
  /// **'새 테스트 충돌로 앱이 강제 종료됩니다. 현재 동의와 실행 적격성에 따라 다음 실행에서 보고서를 전송하거나 폐기합니다. 계속하시겠습니까?'**
  String get crashTestConfirmation;

  /// No description provided for @forceQuit.
  ///
  /// In ko, this message translates to:
  /// **'강제 종료'**
  String get forceQuit;

  /// No description provided for @likedFoodsTutorial.
  ///
  /// In ko, this message translates to:
  /// **'좋아요 한 음식은 여기에서 모아볼 수 있어요'**
  String get likedFoodsTutorial;

  /// No description provided for @likedFoodsTutorialInstruction.
  ///
  /// In ko, this message translates to:
  /// **'하트 버튼을 눌러 좋아요 목록을 확인해 보세요.'**
  String get likedFoodsTutorialInstruction;

  /// No description provided for @menuTutorial.
  ///
  /// In ko, this message translates to:
  /// **'메뉴 아이콘을 눌러주세요'**
  String get menuTutorial;

  /// No description provided for @menuTutorialInstruction.
  ///
  /// In ko, this message translates to:
  /// **'추천 음식 리스트를 설정하러 갈게요.'**
  String get menuTutorialInstruction;

  /// No description provided for @loginBenefits.
  ///
  /// In ko, this message translates to:
  /// **'로그인하면 이런 기능을 쓸 수 있어요'**
  String get loginBenefits;

  /// No description provided for @rouletteBenefits.
  ///
  /// In ko, this message translates to:
  /// **'좋아요 한 음식들을 후보로 룰렛을 돌려 오늘 먹을 메뉴를 골라보세요.'**
  String get rouletteBenefits;

  /// No description provided for @loginSignup.
  ///
  /// In ko, this message translates to:
  /// **'로그인 / 회원가입'**
  String get loginSignup;

  /// No description provided for @maybeLater.
  ///
  /// In ko, this message translates to:
  /// **'나중에 할게요'**
  String get maybeLater;

  /// No description provided for @swipeHint.
  ///
  /// In ko, this message translates to:
  /// **'좌우로 밀어 다른 메뉴 보기'**
  String get swipeHint;

  /// No description provided for @noRecommendation.
  ///
  /// In ko, this message translates to:
  /// **'추천 음식 정보가 없습니다.'**
  String get noRecommendation;

  /// No description provided for @recommendationsUnavailable.
  ///
  /// In ko, this message translates to:
  /// **'추천 음식을 불러올 수 없습니다'**
  String get recommendationsUnavailable;

  /// No description provided for @refreshRecommendations.
  ///
  /// In ko, this message translates to:
  /// **'새로운 추천 보기'**
  String get refreshRecommendations;

  /// No description provided for @recommendationsRefreshing.
  ///
  /// In ko, this message translates to:
  /// **'추천 리스트를 다시 불러오는 중'**
  String get recommendationsRefreshing;

  /// No description provided for @optionalConsentTitle.
  ///
  /// In ko, this message translates to:
  /// **'선택 항목 동의'**
  String get optionalConsentTitle;

  /// No description provided for @serviceDocuments.
  ///
  /// In ko, this message translates to:
  /// **'서비스 이용 문서 확인'**
  String get serviceDocuments;

  /// No description provided for @reviewDocuments.
  ///
  /// In ko, this message translates to:
  /// **'서비스 이용을 위해 확인해 주세요'**
  String get reviewDocuments;

  /// No description provided for @optionalConsentExplanation.
  ///
  /// In ko, this message translates to:
  /// **'선택 항목에 동의하지 않아도 기본 서비스를 이용할 수 있으며, 설정 > 개인정보 및 동의 관리에서 언제든 비동의로 변경할 수 있습니다.'**
  String get optionalConsentExplanation;

  /// No description provided for @agreeAll.
  ///
  /// In ko, this message translates to:
  /// **'전체 확인 및 동의'**
  String get agreeAll;

  /// No description provided for @continueAfterReview.
  ///
  /// In ko, this message translates to:
  /// **'확인하고 계속하기'**
  String get continueAfterReview;

  /// No description provided for @optionalDocumentsUnavailable.
  ///
  /// In ko, this message translates to:
  /// **'현재 선택 개인정보 동의 문서를 불러올 수 없습니다.'**
  String get optionalDocumentsUnavailable;

  /// No description provided for @requiredDocumentsUnavailable.
  ///
  /// In ko, this message translates to:
  /// **'현재 필수 확인 문서를 불러올 수 없습니다.'**
  String get requiredDocumentsUnavailable;

  /// No description provided for @optionalDocumentLabel.
  ///
  /// In ko, this message translates to:
  /// **'[선택] {value1}'**
  String optionalDocumentLabel(String value1);

  /// No description provided for @requiredReviewLabel.
  ///
  /// In ko, this message translates to:
  /// **'[필수 확인] {value1}'**
  String requiredReviewLabel(String value1);

  /// No description provided for @requiredConsentLabel.
  ///
  /// In ko, this message translates to:
  /// **'[필수 동의] {value1}'**
  String requiredConsentLabel(String value1);

  /// No description provided for @documentOpenFailed.
  ///
  /// In ko, this message translates to:
  /// **'문서 전문을 열 수 없습니다.'**
  String get documentOpenFailed;

  /// No description provided for @readFullDocument.
  ///
  /// In ko, this message translates to:
  /// **'전문 보기'**
  String get readFullDocument;

  /// No description provided for @requiredReconsentTitle.
  ///
  /// In ko, this message translates to:
  /// **'중요 약관 변경 안내'**
  String get requiredReconsentTitle;

  /// No description provided for @requiredReconsentInstruction.
  ///
  /// In ko, this message translates to:
  /// **'계속 이용하려면 변경된 내용을 확인해 주세요'**
  String get requiredReconsentInstruction;

  /// No description provided for @requiredReconsentExplanation.
  ///
  /// In ko, this message translates to:
  /// **'중요한 필수 문서가 변경되었습니다. 동의하지 않으면 로그아웃되며, 회원 탈퇴로 처리되지는 않습니다.'**
  String get requiredReconsentExplanation;

  /// No description provided for @agreeAndContinue.
  ///
  /// In ko, this message translates to:
  /// **'동의하고 계속하기'**
  String get agreeAndContinue;

  /// No description provided for @reviewLatestDocument.
  ///
  /// In ko, this message translates to:
  /// **'{value1} 최신 문서를 다시 확인해 주세요.'**
  String reviewLatestDocument(String value1);

  /// No description provided for @optionalConsent.
  ///
  /// In ko, this message translates to:
  /// **'선택 동의'**
  String get optionalConsent;

  /// No description provided for @optionalConsentNotice.
  ///
  /// In ko, this message translates to:
  /// **'선택 항목을 거부하거나 철회해도 기본 서비스를 이용할 수 있습니다.'**
  String get optionalConsentNotice;

  /// No description provided for @privacySettingsFailed.
  ///
  /// In ko, this message translates to:
  /// **'개인정보 동의 설정을 불러오지 못했습니다. 잠시 후 다시 시도해 주세요.'**
  String get privacySettingsFailed;

  /// No description provided for @agree.
  ///
  /// In ko, this message translates to:
  /// **'동의'**
  String get agree;

  /// No description provided for @withdrawItemConfirmation.
  ///
  /// In ko, this message translates to:
  /// **'{value1}를 철회할까요?'**
  String withdrawItemConfirmation(String value1);

  /// No description provided for @withdrawConsentConfirmation.
  ///
  /// In ko, this message translates to:
  /// **'{value1} 동의를 철회할까요?'**
  String withdrawConsentConfirmation(String value1);

  /// No description provided for @withdrawHistoryExplanation.
  ///
  /// In ko, this message translates to:
  /// **'철회하면 검색 이력과 선호도 데이터가 삭제되고 공통 추천으로 전환됩니다.'**
  String get withdrawHistoryExplanation;

  /// No description provided for @withdrawOptionalExplanation.
  ///
  /// In ko, this message translates to:
  /// **'선택 동의를 철회해도 기본 서비스는 계속 이용할 수 있습니다.'**
  String get withdrawOptionalExplanation;

  /// No description provided for @withdrawConsent.
  ///
  /// In ko, this message translates to:
  /// **'동의 철회'**
  String get withdrawConsent;

  /// No description provided for @privacySettingsUpdateFailed.
  ///
  /// In ko, this message translates to:
  /// **'개인정보 동의 설정을 변경하지 못했습니다. 잠시 후 다시 시도해 주세요.'**
  String get privacySettingsUpdateFailed;

  /// No description provided for @lastUpdated.
  ///
  /// In ko, this message translates to:
  /// **'최종 개정일 {value1}'**
  String lastUpdated(String value1);

  /// No description provided for @documentAccessibilityLabel.
  ///
  /// In ko, this message translates to:
  /// **'{value1} 전문 보기'**
  String documentAccessibilityLabel(String value1);

  /// No description provided for @noOptionalConsent.
  ///
  /// In ko, this message translates to:
  /// **'현재 변경할 수 있는 선택 동의가 없습니다.'**
  String get noOptionalConsent;

  /// No description provided for @restoring.
  ///
  /// In ko, this message translates to:
  /// **'복원 중...'**
  String get restoring;

  /// No description provided for @rouletteCandidatesInvalid.
  ///
  /// In ko, this message translates to:
  /// **'룰렛 후보는 2개 이상이어야 합니다.'**
  String get rouletteCandidatesInvalid;

  /// No description provided for @spinTutorial.
  ///
  /// In ko, this message translates to:
  /// **'룰렛 돌리기 버튼을 눌러보세요'**
  String get spinTutorial;

  /// No description provided for @spinTutorialInstruction.
  ///
  /// In ko, this message translates to:
  /// **'좋아요 한 음식 중 하나를 메추리가 골라드려요.'**
  String get spinTutorialInstruction;

  /// No description provided for @rouletteCandidates.
  ///
  /// In ko, this message translates to:
  /// **'룰렛 후보: {value1}'**
  String rouletteCandidates(String value1);

  /// No description provided for @spinHint.
  ///
  /// In ko, this message translates to:
  /// **'룰렛을 돌려 오늘의 음식을 정해보세요'**
  String get spinHint;

  /// No description provided for @foodDetailLabel.
  ///
  /// In ko, this message translates to:
  /// **'{value1} 상세 보기'**
  String foodDetailLabel(String value1);

  /// No description provided for @spin.
  ///
  /// In ko, this message translates to:
  /// **'룰렛 돌리기'**
  String get spin;

  /// No description provided for @spinAgain.
  ///
  /// In ko, this message translates to:
  /// **'다시 돌리기'**
  String get spinAgain;

  /// No description provided for @swipeTutorial.
  ///
  /// In ko, this message translates to:
  /// **'카드를 좌우로 밀어보세요'**
  String get swipeTutorial;

  /// No description provided for @swipeTutorialInstruction.
  ///
  /// In ko, this message translates to:
  /// **'실제로 스와이프하면 다음 안내로 넘어갑니다.'**
  String get swipeTutorialInstruction;

  /// No description provided for @cardTapTutorial.
  ///
  /// In ko, this message translates to:
  /// **'추천 카드를 눌러보세요'**
  String get cardTapTutorial;

  /// No description provided for @cardTapTutorialInstruction.
  ///
  /// In ko, this message translates to:
  /// **'음식 정보와 레시피를 확인할 수 있어요.'**
  String get cardTapTutorialInstruction;

  /// No description provided for @searchTutorial.
  ///
  /// In ko, this message translates to:
  /// **'검색 버튼을 눌러 원하는 음식을 찾아보세요'**
  String get searchTutorial;

  /// No description provided for @searchTutorialInstruction.
  ///
  /// In ko, this message translates to:
  /// **'오른쪽 위 검색 아이콘을 눌러주세요.'**
  String get searchTutorialInstruction;

  /// No description provided for @loginFailedShort.
  ///
  /// In ko, this message translates to:
  /// **'로그인을 완료하지 못했습니다'**
  String get loginFailedShort;

  /// No description provided for @optionalConsentSaveFailed.
  ///
  /// In ko, this message translates to:
  /// **'선택 동의 상태를 저장하지 못했습니다. 설정에서 다시 시도해 주세요.'**
  String get optionalConsentSaveFailed;

  /// No description provided for @versionCheckFailed.
  ///
  /// In ko, this message translates to:
  /// **'앱 버전 정보를 확인할 수 없습니다. 네트워크 연결을 확인하고 다시 시도해 주세요.'**
  String get versionCheckFailed;

  /// No description provided for @versionPolicyMissingDebug.
  ///
  /// In ko, this message translates to:
  /// **'버전 정책 API를 찾을 수 없습니다 (HTTP 404). 새 Backend 코드를 실행하거나 배포한 뒤 다시 시도해 주세요.'**
  String get versionPolicyMissingDebug;

  /// No description provided for @versionServiceUnavailable.
  ///
  /// In ko, this message translates to:
  /// **'앱 버전 확인 서비스를 이용할 수 없습니다. 잠시 후 다시 시도해 주세요.'**
  String get versionServiceUnavailable;

  /// No description provided for @videoStatistics.
  ///
  /// In ko, this message translates to:
  /// **'추천 {value1} · 조회수 {value2}'**
  String videoStatistics(String value1, String value2);

  /// No description provided for @skip.
  ///
  /// In ko, this message translates to:
  /// **'건너뛰기'**
  String get skip;

  /// No description provided for @storeOpenFailed.
  ///
  /// In ko, this message translates to:
  /// **'스토어를 열 수 없습니다. 잠시 후 다시 시도해 주세요.'**
  String get storeOpenFailed;

  /// No description provided for @requiredUpdateMessage.
  ///
  /// In ko, this message translates to:
  /// **'안정적인 서비스 이용을 위해 최신 버전 {value1}으로 업데이트해 주세요.'**
  String requiredUpdateMessage(String value1);

  /// No description provided for @optionalUpdateMessage.
  ///
  /// In ko, this message translates to:
  /// **'최신 버전 {value1}으로 업데이트하고 새로운 기능과 개선 사항을 만나보세요.'**
  String optionalUpdateMessage(String value1);

  /// No description provided for @later.
  ///
  /// In ko, this message translates to:
  /// **'나중에'**
  String get later;

  /// No description provided for @openingStore.
  ///
  /// In ko, this message translates to:
  /// **'스토어 여는 중…'**
  String get openingStore;

  /// No description provided for @update.
  ///
  /// In ko, this message translates to:
  /// **'업데이트'**
  String get update;

  /// No description provided for @checkUpdate.
  ///
  /// In ko, this message translates to:
  /// **'업데이트 확인'**
  String get checkUpdate;

  /// No description provided for @updateRequired.
  ///
  /// In ko, this message translates to:
  /// **'업데이트가 필요해요'**
  String get updateRequired;

  /// No description provided for @updateAvailable.
  ///
  /// In ko, this message translates to:
  /// **'새 버전이 있어요'**
  String get updateAvailable;

  /// No description provided for @tapImageHint.
  ///
  /// In ko, this message translates to:
  /// **'사진을 누르면 상세 정보를 볼 수 있어요'**
  String get tapImageHint;

  /// No description provided for @loginRequired.
  ///
  /// In ko, this message translates to:
  /// **'로그인이 필요합니다'**
  String get loginRequired;

  /// No description provided for @loginNoticePrefix.
  ///
  /// In ko, this message translates to:
  /// **'로그인하면 '**
  String get loginNoticePrefix;

  /// No description provided for @loginTermsTitle.
  ///
  /// In ko, this message translates to:
  /// **'메추리 이용약관'**
  String get loginTermsTitle;

  /// No description provided for @loginNoticeConjunction.
  ///
  /// In ko, this message translates to:
  /// **'에 동의하고 '**
  String get loginNoticeConjunction;

  /// No description provided for @loginNoticeSuffix.
  ///
  /// In ko, this message translates to:
  /// **'을 확인한 것으로 봅니다.'**
  String get loginNoticeSuffix;

  /// No description provided for @providerLoginProgress.
  ///
  /// In ko, this message translates to:
  /// **'{value1} 로그인 처리 중입니다.'**
  String providerLoginProgress(String value1);

  /// No description provided for @continueAsGuest.
  ///
  /// In ko, this message translates to:
  /// **'게스트로 계속하기'**
  String get continueAsGuest;

  /// No description provided for @noRequiredDocuments.
  ///
  /// In ko, this message translates to:
  /// **'현재 필수 확인 문서가 없습니다.'**
  String get noRequiredDocuments;

  /// No description provided for @termsAndPrivacyDocuments.
  ///
  /// In ko, this message translates to:
  /// **'약관 및 개인정보 문서'**
  String get termsAndPrivacyDocuments;

  /// No description provided for @documentsFailed.
  ///
  /// In ko, this message translates to:
  /// **'동의 문서를 불러오지 못했습니다.'**
  String get documentsFailed;

  /// No description provided for @documentMetadata.
  ///
  /// In ko, this message translates to:
  /// **'최종 개정일 {value1}. {value2}. {value3}.'**
  String documentMetadata(String value1, String value2, String value3);

  /// No description provided for @continueWithProvider.
  ///
  /// In ko, this message translates to:
  /// **'{value1}로 계속하기'**
  String continueWithProvider(String value1);

  /// No description provided for @foodSearch.
  ///
  /// In ko, this message translates to:
  /// **'음식 검색'**
  String get foodSearch;

  /// No description provided for @appLogo.
  ///
  /// In ko, this message translates to:
  /// **'앱 로고'**
  String get appLogo;

  /// No description provided for @selectedCount.
  ///
  /// In ko, this message translates to:
  /// **'{value1}개 선택됨'**
  String selectedCount(String value1);

  /// No description provided for @login.
  ///
  /// In ko, this message translates to:
  /// **'로그인'**
  String get login;

  /// No description provided for @profileMenu.
  ///
  /// In ko, this message translates to:
  /// **'프로필 메뉴'**
  String get profileMenu;

  /// No description provided for @languageLabel.
  ///
  /// In ko, this message translates to:
  /// **'언어'**
  String get languageLabel;

  /// No description provided for @systemLanguage.
  ///
  /// In ko, this message translates to:
  /// **'시스템 설정 따르기'**
  String get systemLanguage;

  /// No description provided for @languageSaveFailed.
  ///
  /// In ko, this message translates to:
  /// **'언어 설정을 저장하지 못했어요. 다시 시도해 주세요.'**
  String get languageSaveFailed;

  /// No description provided for @languageLoadFailed.
  ///
  /// In ko, this message translates to:
  /// **'언어 설정을 불러오지 못했어요. 다시 시도해 주세요.'**
  String get languageLoadFailed;

  /// No description provided for @japaneseContentUnavailable.
  ///
  /// In ko, this message translates to:
  /// **'일본어 서비스를 준비 중입니다. 잠시 후 다시 시도해 주세요.'**
  String get japaneseContentUnavailable;

  /// No description provided for @japaneseRecipeUnavailable.
  ///
  /// In ko, this message translates to:
  /// **'일본어 레시피는 아직 제공되지 않습니다.'**
  String get japaneseRecipeUnavailable;

  /// No description provided for @japaneseVideosUnavailable.
  ///
  /// In ko, this message translates to:
  /// **'일본어 영상은 아직 제공되지 않습니다.'**
  String get japaneseVideosUnavailable;

  /// No description provided for @responseLanguageMismatch.
  ///
  /// In ko, this message translates to:
  /// **'선택한 언어의 응답을 받지 못했어요. 다시 시도해 주세요.'**
  String get responseLanguageMismatch;

  /// No description provided for @languageRequestExpired.
  ///
  /// In ko, this message translates to:
  /// **'언어가 변경되었습니다. 다시 조회해 주세요.'**
  String get languageRequestExpired;
}

class _AppLocalizationsDelegate
    extends LocalizationsDelegate<AppLocalizations> {
  const _AppLocalizationsDelegate();

  @override
  Future<AppLocalizations> load(Locale locale) {
    return SynchronousFuture<AppLocalizations>(lookupAppLocalizations(locale));
  }

  @override
  bool isSupported(Locale locale) =>
      <String>['ja', 'ko'].contains(locale.languageCode);

  @override
  bool shouldReload(_AppLocalizationsDelegate old) => false;
}

AppLocalizations lookupAppLocalizations(Locale locale) {
  // Lookup logic when only language code is specified.
  switch (locale.languageCode) {
    case 'ja':
      return AppLocalizationsJa();
    case 'ko':
      return AppLocalizationsKo();
  }

  throw FlutterError(
    'AppLocalizations.delegate failed to load unsupported locale "$locale". This is likely '
    'an issue with the localizations generation tool. Please file an issue '
    'on GitHub with a reproducible sample app and the gen-l10n configuration '
    'that was used.',
  );
}
