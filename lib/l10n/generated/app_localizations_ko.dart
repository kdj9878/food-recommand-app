// ignore: unused_import
import 'package:intl/intl.dart' as intl;
import 'app_localizations.dart';

// ignore_for_file: type=lint

/// The translations for Korean (`ko`).
class AppLocalizationsKo extends AppLocalizations {
  AppLocalizationsKo([String locale = 'ko']) : super(locale);

  @override
  String get appTitle => '메추리';

  @override
  String get recommendationLabel => '추천 음식';

  @override
  String get deviceStorageFailed => '기기 인증 정보를 안전하게 저장할 수 없습니다. 다시 시도해 주세요.';

  @override
  String get appStartFailed => '앱을 시작할 수 없습니다. 잠시 후 다시 시도해 주세요.';

  @override
  String get configurationFailed => '앱 설정을 확인할 수 없습니다. 관리자에게 문의해 주세요.';

  @override
  String get launchImageLabel => '메추리, Menu Recommendation List';

  @override
  String get requestFailed => '요청을 완료하지 못했어요. 잠시 후 다시 시도해 주세요.';

  @override
  String get sessionRestoreFailed => '로그인 상태를 복원할 수 없습니다.';

  @override
  String get loginFailed => '로그인을 완료하지 못했어요. 잠시 후 다시 시도해 주세요.';

  @override
  String get historyConsentUpdateFailed => '이력 활용 동의 상태를 변경하지 못했습니다.';

  @override
  String get historyConsentLoadFailed =>
      '이력 활용 동의 정보를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.';

  @override
  String get consentDocumentsFailed => '개인정보 동의 문서를 불러오지 못했습니다.';

  @override
  String get consentDocumentsRetry => '동의 문서를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.';

  @override
  String get requiredDocumentsFailed => '필수 동의 문서를 불러오지 못했습니다.';

  @override
  String get requiredDocumentsRetry => '필수 동의 문서를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.';

  @override
  String get requiredConsentSaveFailed => '필수 동의를 저장하지 못했습니다.';

  @override
  String get optionalConsentsFailed => '개인정보 선택 동의를 불러오지 못했습니다.';

  @override
  String get optionalConsentsRetry => '선택 동의 정보를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.';

  @override
  String get optionalConsentUpdateFailed => '개인정보 선택 동의를 변경하지 못했습니다.';

  @override
  String get requestFailedShort => '요청을 완료하지 못했어요.';

  @override
  String get profileUpdateRequestFailed => '프로필 변경 요청에 실패했습니다.';

  @override
  String get profileUpdateRetry => '프로필 변경을 완료하지 못했어요. 잠시 후 다시 시도해 주세요.';

  @override
  String get profileLoadFailed => '프로필 정보를 불러오지 못했습니다.';

  @override
  String get profileLoadRetry => '프로필 정보를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.';

  @override
  String get accountDeletionFailed => '회원 탈퇴 요청에 실패했습니다.';

  @override
  String get loginRequiredAgain => '다시 로그인이 필요해요. 로그인 후 이용해 주세요.';

  @override
  String retryMessage(String value1) {
    return '$value1 잠시 후 다시 시도해 주세요.';
  }

  @override
  String get consentLoadRetry => '동의 정보를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.';

  @override
  String get preferencesLoadFailed => '추천 설정을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.';

  @override
  String get loginStorageFailed => '로그인 정보를 안전하게 저장할 수 없습니다.';

  @override
  String get recommendationsLoadFailed => '음식 추천을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.';

  @override
  String get recommendationsConnectionFailed =>
      '음식 추천을 불러오지 못했어요. 인터넷 연결을 확인하거나 잠시 후 다시 시도해 주세요.';

  @override
  String get recommendationSelectionFailed =>
      '추천 선택 이력을 저장하지 못했어요. 잠시 후 다시 시도해 주세요.';

  @override
  String get searchResultsFailed => '검색 결과를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.';

  @override
  String get searchCountFailed => '조회 대상 건수를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.';

  @override
  String get searchHistoryFailed => '검색 이력을 저장하지 못했어요. 잠시 후 다시 시도해 주세요.';

  @override
  String get searchSelectionFailed => '검색 선택 이력을 저장하지 못했어요. 잠시 후 다시 시도해 주세요.';

  @override
  String get searchOptionsFailed => '검색 조건을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.';

  @override
  String get foodDetailFailed => '음식 상세 정보를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.';

  @override
  String get likedFoodsFailed => '좋아요 한 음식을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.';

  @override
  String get likeSaveFailed => '좋아요를 저장하지 못했어요. 잠시 후 다시 시도해 주세요.';

  @override
  String get likeRemoveFailed => '좋아요를 해제하지 못했어요. 잠시 후 다시 시도해 주세요.';

  @override
  String get videosLoadFailed => '먹방 영상을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.';

  @override
  String providerNotSupported(String value1) {
    return '$value1 로그인은 아직 지원하지 않습니다.';
  }

  @override
  String get appleUnavailable => '이 기기에서는 Apple 로그인을 사용할 수 없습니다.';

  @override
  String get appleLoginRetry => 'Apple 로그인을 완료하지 못했어요. 잠시 후 다시 시도해 주세요.';

  @override
  String get appleLoginFailed => 'Apple 로그인에 실패했습니다. 다시 시도해 주세요.';

  @override
  String get appleGoogleConsentUnsupported =>
      'Apple 계정에는 Google 프로필 동의를 적용할 수 없습니다.';

  @override
  String get appleAuthenticationFailed =>
      'Apple 계정 인증에 실패했습니다. 계정 상태를 확인하고 다시 시도해 주세요.';

  @override
  String get appleResponseFailed => 'Apple 로그인 응답을 확인하지 못했습니다. 다시 시도해 주세요.';

  @override
  String get appleRequestFailed =>
      'Apple 로그인 요청을 처리하지 못했습니다. 앱을 다시 연 뒤 시도해 주세요.';

  @override
  String get tenThousandUnit => '만';

  @override
  String get thousandUnit => '천';

  @override
  String get loginCancelled => '로그인이 취소되었습니다.';

  @override
  String get serviceTerms => '서비스 이용약관';

  @override
  String get privacyPolicy => '개인정보 처리방침';

  @override
  String get historyUsage => '검색·행동 이력 활용';

  @override
  String get googleUnavailable => '이 기기에서는 Google 로그인을 사용할 수 없어요.';

  @override
  String get googleLoginRetry => 'Google 로그인을 완료하지 못했어요. 잠시 후 다시 시도해 주세요.';

  @override
  String get googleAccountCheckRequired =>
      'Google 계정 확인이 필요합니다. 다시 로그인한 뒤 시도해 주세요.';

  @override
  String get googleProfileCancelled => 'Google 프로필 정보 제공이 취소되었습니다.';

  @override
  String get googleProfilePermissionFailed => 'Google 프로필 정보 권한을 확인하지 못했습니다.';

  @override
  String get googleProfileFailed => 'Google 프로필 정보를 불러오지 못했습니다.';

  @override
  String get googleProfileRetry => 'Google 프로필 정보를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.';

  @override
  String get member => '회원';

  @override
  String get sortLatest => '최신순';

  @override
  String get sortLikes => '추천순';

  @override
  String get sortViews => '조회수순';

  @override
  String get releaseApp => '앱';

  @override
  String get releaseServer => '서버';

  @override
  String get releaseFood => '음식';

  @override
  String get releaseChange => '변경';

  @override
  String get preferencesTutorial => '내 취향에 맞는 추천 음식 리스트를 만들어보세요';

  @override
  String get preferencesTutorialInstruction =>
      '요리 유형과 카테고리를 선택한 뒤 아래 저장 버튼을 눌러주세요.';

  @override
  String get recommendationSettings => '추천 음식 리스트 설정';

  @override
  String get preferredCuisines => '추천받을 음식의 요리 유형';

  @override
  String get preferredCategories => '추천받을 음식의 카테고리';

  @override
  String get preferencesSaveFailed => '추천 설정을 저장하지 못했어요. 잠시 후 다시 시도해 주세요.';

  @override
  String get saving => '저장 중';

  @override
  String get save => '저장';

  @override
  String get retry => '다시 시도';

  @override
  String get noVideos => '등록된 먹방 영상이 없습니다.';

  @override
  String get videoOriginalLanguageNotice => '영상 제목과 음성은 원문 언어로 제공됩니다.';

  @override
  String get videoOpenFailed => '영상을 열 수 없습니다.';

  @override
  String get recipePreparing => '레시피를 준비 중입니다.';

  @override
  String foodRecipeTitle(String value1) {
    return '$value1 AI 간단 레시피';
  }

  @override
  String minutes(String value1) {
    return '$value1분';
  }

  @override
  String get ingredients => '필요한 재료';

  @override
  String get recipeSteps => '간단한 레시피';

  @override
  String get difficultyEasy => '쉬움';

  @override
  String get difficultyMedium => '보통';

  @override
  String get difficultyHard => '어려움';

  @override
  String get detailTabTutorial => '상세 탭을 직접 눌러보세요';

  @override
  String get likeTutorial => '하트를 눌러 마음에 드는 음식을 저장해보세요';

  @override
  String get detailTabInstruction => '먹방 영상이나 AI 간단 레시피 탭을 선택해 주세요.';

  @override
  String get loginTutorialInstruction => '로그인이 필요하면 기존 로그인 안내가 이어집니다.';

  @override
  String get back => '뒤로가기';

  @override
  String get likeUpdateFailed => '좋아요를 변경하지 못했어요. 잠시 후 다시 시도해 주세요.';

  @override
  String get foodLike => '음식 좋아요';

  @override
  String get description => '설명';

  @override
  String get videos => '먹방 영상';

  @override
  String get aiRecipe => 'AI 간단 레시피';

  @override
  String get releaseNotes => '업데이트 내역';

  @override
  String currentVersion(String value1) {
    return '현재 앱 버전 $value1';
  }

  @override
  String get releaseNotesFailed => '업데이트 내역을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.';

  @override
  String get noReleaseNotes => '아직 등록된 업데이트 내역이 없어요.';

  @override
  String get moreReleaseNotes => '이전 업데이트 더 보기';

  @override
  String get serviceUpdate => '서비스 업데이트';

  @override
  String releaseDate(String value1, String value2) {
    return '내역 공개일 $value1\n$value2';
  }

  @override
  String get chooseSearchConditions => '검색 조건을 선택해 주세요.';

  @override
  String get countLoading => '조회 대상 확인 중…';

  @override
  String get countUnavailable => '조회 대상 건수를 불러오지 못했어요.';

  @override
  String matchingCount(String value1) {
    return '조회 대상 $value1개';
  }

  @override
  String selectLabel(String value1) {
    return '$value1 선택';
  }

  @override
  String get close => '닫기';

  @override
  String get retryCount => '건수 다시 확인';

  @override
  String get selectionDone => '선택 완료';

  @override
  String get cuisineType => '요리 유형';

  @override
  String get category => '카테고리';

  @override
  String get tags => '태그';

  @override
  String get searchWithConditions => '이 조건으로 검색';

  @override
  String searchFoodCount(String value1) {
    return '음식 $value1개 검색';
  }

  @override
  String get foodNameHint => '음식 이름을 입력하세요.';

  @override
  String get noSearchResults => '검색 결과가 없습니다.';

  @override
  String get settingsTutorial => '추천 음식 리스트 설정을 눌러주세요';

  @override
  String get settingsTutorialInstruction => '요리 유형과 카테고리를 내 취향에 맞게 선택할 수 있어요.';

  @override
  String get settings => '설정';

  @override
  String get privacySettings => '개인정보 및 동의 관리';

  @override
  String get privacySettingsDescription => '선택 동의 상태와 문서 전문을 확인합니다.';

  @override
  String get deleteAccount => '회원 탈퇴';

  @override
  String get deleteAccountConfirmation => '탈퇴하면 계정과 관련 데이터가 삭제됩니다. 계속하시겠습니까?';

  @override
  String get cancel => '취소';

  @override
  String get delete => '탈퇴';

  @override
  String get rouletteTutorial => '좋아요 음식으로 룰렛을 돌려보세요';

  @override
  String get rouletteTutorialInstruction => '룰렛 영역을 눌러 실제 추첨 화면으로 이동해 주세요.';

  @override
  String get likedFoods => '좋아요 한 음식';

  @override
  String get removeAll => '전체 삭제';

  @override
  String get addMoreLikedFoods => '좋아요 한 음식을 더 추가해 주세요';

  @override
  String get rouletteMinimumDescription => '룰렛을 돌리려면 좋아요 한 음식이 2개 이상 필요해요.';

  @override
  String get confirm => '확인';

  @override
  String get removeConfirmation => '정말로 삭제하시겠습니까?';

  @override
  String get rouletteTitle => '좋아요 음식 룰렛';

  @override
  String rouletteCandidateCount(String value1) {
    return '$value1개의 음식 중 하나를 골라드려요';
  }

  @override
  String get rouletteMinimum => '좋아요 한 음식이 2개 이상 필요해요';

  @override
  String get noLikedFoods => '좋아요 한 음식이 없습니다.';

  @override
  String get addLikedFoodsHint => '음식 상세 화면에서 하트를 눌러 추가해 보세요.';

  @override
  String get likedFoodsUnavailable => '좋아요 한 음식을 불러올 수 없습니다.';

  @override
  String get menuSettingsTutorial => '설정 버튼을 눌러주세요';

  @override
  String get menuSettingsInstruction => '추천 리스트 설정 메뉴로 이동합니다.';

  @override
  String get menu => '메뉴';

  @override
  String get crashTest => 'Crashlytics 테스트';

  @override
  String get logout => '로그아웃';

  @override
  String get crashTestConfirmation =>
      '새 테스트 충돌로 앱이 강제 종료됩니다. 현재 동의와 실행 적격성에 따라 다음 실행에서 보고서를 전송하거나 폐기합니다. 계속하시겠습니까?';

  @override
  String get forceQuit => '강제 종료';

  @override
  String get likedFoodsTutorial => '좋아요 한 음식은 여기에서 모아볼 수 있어요';

  @override
  String get likedFoodsTutorialInstruction => '하트 버튼을 눌러 좋아요 목록을 확인해 보세요.';

  @override
  String get menuTutorial => '메뉴 아이콘을 눌러주세요';

  @override
  String get menuTutorialInstruction => '추천 음식 리스트를 설정하러 갈게요.';

  @override
  String get loginBenefits => '로그인하면 이런 기능을 쓸 수 있어요';

  @override
  String get rouletteBenefits => '좋아요 한 음식들을 후보로 룰렛을 돌려 오늘 먹을 메뉴를 골라보세요.';

  @override
  String get loginSignup => '로그인 / 회원가입';

  @override
  String get maybeLater => '나중에 할게요';

  @override
  String get swipeHint => '좌우로 밀어 다른 메뉴 보기';

  @override
  String get noRecommendation => '추천 음식 정보가 없습니다.';

  @override
  String get recommendationsUnavailable => '추천 음식을 불러올 수 없습니다';

  @override
  String get refreshRecommendations => '새로운 추천 보기';

  @override
  String get recommendationsRefreshing => '추천 리스트를 다시 불러오는 중';

  @override
  String get optionalConsentTitle => '선택 항목 동의';

  @override
  String get serviceDocuments => '서비스 이용 문서 확인';

  @override
  String get reviewDocuments => '서비스 이용을 위해 확인해 주세요';

  @override
  String get optionalConsentExplanation =>
      '선택 항목에 동의하지 않아도 기본 서비스를 이용할 수 있으며, 설정 > 개인정보 및 동의 관리에서 언제든 비동의로 변경할 수 있습니다.';

  @override
  String get agreeAll => '전체 확인 및 동의';

  @override
  String get continueAfterReview => '확인하고 계속하기';

  @override
  String get optionalDocumentsUnavailable => '현재 선택 개인정보 동의 문서를 불러올 수 없습니다.';

  @override
  String get requiredDocumentsUnavailable => '현재 필수 확인 문서를 불러올 수 없습니다.';

  @override
  String optionalDocumentLabel(String value1) {
    return '[선택] $value1';
  }

  @override
  String requiredReviewLabel(String value1) {
    return '[필수 확인] $value1';
  }

  @override
  String requiredConsentLabel(String value1) {
    return '[필수 동의] $value1';
  }

  @override
  String get documentOpenFailed => '문서 전문을 열 수 없습니다.';

  @override
  String get readFullDocument => '전문 보기';

  @override
  String get requiredReconsentTitle => '중요 약관 변경 안내';

  @override
  String get requiredReconsentInstruction => '계속 이용하려면 변경된 내용을 확인해 주세요';

  @override
  String get requiredReconsentExplanation =>
      '중요한 필수 문서가 변경되었습니다. 동의하지 않으면 로그아웃되며, 회원 탈퇴로 처리되지는 않습니다.';

  @override
  String get agreeAndContinue => '동의하고 계속하기';

  @override
  String reviewLatestDocument(String value1) {
    return '$value1 최신 문서를 다시 확인해 주세요.';
  }

  @override
  String get optionalConsent => '선택 동의';

  @override
  String get optionalConsentNotice => '선택 항목을 거부하거나 철회해도 기본 서비스를 이용할 수 있습니다.';

  @override
  String get privacySettingsFailed =>
      '개인정보 동의 설정을 불러오지 못했습니다. 잠시 후 다시 시도해 주세요.';

  @override
  String get agree => '동의';

  @override
  String withdrawItemConfirmation(String value1) {
    return '$value1를 철회할까요?';
  }

  @override
  String withdrawConsentConfirmation(String value1) {
    return '$value1 동의를 철회할까요?';
  }

  @override
  String get withdrawHistoryExplanation =>
      '철회하면 검색 이력과 선호도 데이터가 삭제되고 공통 추천으로 전환됩니다.';

  @override
  String get withdrawOptionalExplanation =>
      '선택 동의를 철회해도 기본 서비스는 계속 이용할 수 있습니다.';

  @override
  String get withdrawConsent => '동의 철회';

  @override
  String get privacySettingsUpdateFailed =>
      '개인정보 동의 설정을 변경하지 못했습니다. 잠시 후 다시 시도해 주세요.';

  @override
  String lastUpdated(String value1) {
    return '최종 개정일 $value1';
  }

  @override
  String documentAccessibilityLabel(String value1) {
    return '$value1 전문 보기';
  }

  @override
  String get noOptionalConsent => '현재 변경할 수 있는 선택 동의가 없습니다.';

  @override
  String get restoring => '복원 중...';

  @override
  String get rouletteCandidatesInvalid => '룰렛 후보는 2개 이상이어야 합니다.';

  @override
  String get spinTutorial => '룰렛 돌리기 버튼을 눌러보세요';

  @override
  String get spinTutorialInstruction => '좋아요 한 음식 중 하나를 메추리가 골라드려요.';

  @override
  String rouletteCandidates(String value1) {
    return '룰렛 후보: $value1';
  }

  @override
  String get spinHint => '룰렛을 돌려 오늘의 음식을 정해보세요';

  @override
  String foodDetailLabel(String value1) {
    return '$value1 상세 보기';
  }

  @override
  String get spin => '룰렛 돌리기';

  @override
  String get spinAgain => '다시 돌리기';

  @override
  String get swipeTutorial => '카드를 좌우로 밀어보세요';

  @override
  String get swipeTutorialInstruction => '실제로 스와이프하면 다음 안내로 넘어갑니다.';

  @override
  String get cardTapTutorial => '추천 카드를 눌러보세요';

  @override
  String get cardTapTutorialInstruction => '음식 정보와 레시피를 확인할 수 있어요.';

  @override
  String get searchTutorial => '검색 버튼을 눌러 원하는 음식을 찾아보세요';

  @override
  String get searchTutorialInstruction => '오른쪽 위 검색 아이콘을 눌러주세요.';

  @override
  String get loginFailedShort => '로그인을 완료하지 못했습니다';

  @override
  String get optionalConsentSaveFailed =>
      '선택 동의 상태를 저장하지 못했습니다. 설정에서 다시 시도해 주세요.';

  @override
  String get versionCheckFailed =>
      '앱 버전 정보를 확인할 수 없습니다. 네트워크 연결을 확인하고 다시 시도해 주세요.';

  @override
  String get versionPolicyMissingDebug =>
      '버전 정책 API를 찾을 수 없습니다 (HTTP 404). 새 Backend 코드를 실행하거나 배포한 뒤 다시 시도해 주세요.';

  @override
  String get versionServiceUnavailable =>
      '앱 버전 확인 서비스를 이용할 수 없습니다. 잠시 후 다시 시도해 주세요.';

  @override
  String videoStatistics(String value1, String value2) {
    return '추천 $value1 · 조회수 $value2';
  }

  @override
  String get skip => '건너뛰기';

  @override
  String get storeOpenFailed => '스토어를 열 수 없습니다. 잠시 후 다시 시도해 주세요.';

  @override
  String requiredUpdateMessage(String value1) {
    return '안정적인 서비스 이용을 위해 최신 버전 $value1으로 업데이트해 주세요.';
  }

  @override
  String optionalUpdateMessage(String value1) {
    return '최신 버전 $value1으로 업데이트하고 새로운 기능과 개선 사항을 만나보세요.';
  }

  @override
  String get later => '나중에';

  @override
  String get openingStore => '스토어 여는 중…';

  @override
  String get update => '업데이트';

  @override
  String get checkUpdate => '업데이트 확인';

  @override
  String get updateRequired => '업데이트가 필요해요';

  @override
  String get updateAvailable => '새 버전이 있어요';

  @override
  String get tapImageHint => '사진을 누르면 상세 정보를 볼 수 있어요';

  @override
  String get loginRequired => '로그인이 필요합니다';

  @override
  String get loginNoticePrefix => '로그인하면 ';

  @override
  String get loginTermsTitle => '메추리 이용약관';

  @override
  String get loginNoticeConjunction => '에 동의하고 ';

  @override
  String get loginNoticeSuffix => '을 확인한 것으로 봅니다.';

  @override
  String providerLoginProgress(String value1) {
    return '$value1 로그인 처리 중입니다.';
  }

  @override
  String get continueAsGuest => '게스트로 계속하기';

  @override
  String get noRequiredDocuments => '현재 필수 확인 문서가 없습니다.';

  @override
  String get termsAndPrivacyDocuments => '약관 및 개인정보 문서';

  @override
  String get documentsFailed => '동의 문서를 불러오지 못했습니다.';

  @override
  String documentMetadata(String value1, String value2, String value3) {
    return '최종 개정일 $value1. $value2. $value3.';
  }

  @override
  String continueWithProvider(String value1) {
    return '$value1로 계속하기';
  }

  @override
  String get foodSearch => '음식 검색';

  @override
  String get appLogo => '앱 로고';

  @override
  String selectedCount(String value1) {
    return '$value1개 선택됨';
  }

  @override
  String get login => '로그인';

  @override
  String get profileMenu => '프로필 메뉴';

  @override
  String get languageLabel => '언어';

  @override
  String get systemLanguage => '시스템 설정 따르기';

  @override
  String get languageSaveFailed => '언어 설정을 저장하지 못했어요. 다시 시도해 주세요.';

  @override
  String get languageLoadFailed => '언어 설정을 불러오지 못했어요. 다시 시도해 주세요.';

  @override
  String get japaneseContentUnavailable => '일본어 서비스를 준비 중입니다. 잠시 후 다시 시도해 주세요.';

  @override
  String get japaneseRecipeUnavailable => '일본어 레시피는 아직 제공되지 않습니다.';

  @override
  String get japaneseVideosUnavailable => '일본어 영상은 아직 제공되지 않습니다.';

  @override
  String get responseLanguageMismatch => '선택한 언어의 응답을 받지 못했어요. 다시 시도해 주세요.';

  @override
  String get languageRequestExpired => '언어가 변경되었습니다. 다시 조회해 주세요.';
}
