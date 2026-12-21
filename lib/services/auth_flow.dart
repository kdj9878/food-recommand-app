import 'dart:async';
import 'dart:developer' as developer;

import 'package:flutter/material.dart';

import '../models/auth_provider.dart';
import '../models/consent_document.dart';
import '../models/consent_type.dart';
import '../models/privacy_consent_selection.dart';
import '../models/sign_up_profile.dart';
import '../models/user_profile.dart';
import '../repositories/auth_repository.dart';
import '../repositories/food_repository.dart';
import 'personal_data_processing_consent_service.dart';
import '../screens/privacy_consent_screen.dart';
import '../screens/required_reconsent_screen.dart';
import '../navigation/slide_page_route.dart';

/// 인증 실패의 민감하지 않은 진단 정보를 기록하는 함수.
typedef AuthDiagnosticLogger =
    void Function(String event, Object error, StackTrace stackTrace);

/// SSO 로그인, 신규 회원가입, 에러 표시를 포함한 인증 화면 흐름을 실행.
class AuthFlow {
  /// 인증 화면 흐름을 생성
  const AuthFlow({
    required this.authRepository,
    required this.foodRepository,
    this.logDiagnostic,
  });

  /// 인증 기능을 제공하는 저장소.
  final AuthRepository authRepository;

  /// 추천 음식 옵션을 제공하는 저장소.
  final FoodRepository foodRepository;

  /// 테스트 또는 별도 관측 경계에서 사용할 인증 진단 기록 함수.
  final AuthDiagnosticLogger? logDiagnostic;

  /// [provider] 로그인 결과에 따라 [context]에서 로그인 또는 회원가입을 진행.
  ///
  /// 로그인·가입이 완료되면 회원 프로필을 반환. 취소, 인증 오류 또는 화면이
  /// dispose된 경우 `null`을 반환하며, 신규 가입 완료 후에만
  /// [onRegistrationCompleted]를 호출. 미가입 계정이면 동의 문서를 조회하기 전
  /// [onRegistrationRequired]를 호출해 로그인 안내 UI를 정리할 기회를 제공.
  /// 인증 오류는 최상위 대화상자로 안내하며 사용자 확인 대기 없이 `null` 반환.
  Future<UserProfile?> signInWithProvider(
    BuildContext context,
    AuthProvider provider, {
    Future<void> Function()? onRegistrationRequired,
    Future<void> Function()? onRegistrationCompleted,
  }) async {
    final processing = PersonalDataProcessingConsentService.instance;
    final reset = processing.reset();
    final sessionRevision = processing.sessionRevision;
    try {
      await reset;
      if (!processing.isCurrentSession(sessionRevision)) return null;
      final session = await authRepository.signInWithProvider(provider);
      if (!context.mounted || !processing.isCurrentSession(sessionRevision)) {
        return null;
      }

      if (session.isRegistered) {
        final profile = session.userProfile ?? const UserProfile.signedIn();
        return await _completeRegisteredLogin(
          context,
          profile,
          sessionRevision,
        );
      }

      await onRegistrationRequired?.call();
      if (!context.mounted || !processing.isCurrentSession(sessionRevision)) {
        return null;
      }

      final documents = _documentsForProvider(
        await authRepository.getConsentDocuments(),
        provider,
      );
      if (!documents.any((document) => document.required)) {
        throw const AuthException('현재 필수 확인 문서를 불러올 수 없습니다.');
      }
      if (!context.mounted || !processing.isCurrentSession(sessionRevision)) {
        return null;
      }

      final consentSelection = await Navigator.of(context)
          .push<PrivacyConsentSelection>(
            createSlidePageRoute<PrivacyConsentSelection>(
              PrivacyConsentScreen(
                consentRepository: authRepository,
                initialDocuments: documents,
              ),
            ),
          );
      if (!processing.isCurrentSession(sessionRevision)) return null;
      if (!context.mounted || consentSelection == null) {
        // 가입하지 않은 SSO 계정의 인증 상태가 다음 시도에 남지 않도록 정리
        await authRepository.signOut();
        return null;
      }

      final profile = await authRepository.signUp(
        SignUpProfile(
          account: session.account,
          requiredConsentDocumentIds: consentSelection.requiredDocumentIds,
        ),
      );
      if (!context.mounted || !processing.isCurrentSession(sessionRevision)) {
        return null;
      }

      final updatedProfile = await _saveOptionalConsents(
        context,
        consentSelection,
        profile,
        provider,
        sessionRevision,
      );
      if (updatedProfile == null ||
          !processing.isCurrentSession(sessionRevision)) {
        return null;
      }
      await onRegistrationCompleted?.call();
      return updatedProfile;
    } on AuthCanceledException {
      return null;
    } on AuthException catch (error, stackTrace) {
      if (!processing.isCurrentSession(sessionRevision)) return null;
      (logDiagnostic ?? _defaultLogDiagnostic)(
        'authentication_failed:${provider.id}',
        error,
        stackTrace,
      );
      if (context.mounted) {
        // 로그인 모달보다 위에서 실패를 안내해 배경 SnackBar 가림 방지
        unawaited(
          showDialog<void>(
            context: context,
            builder: (dialogContext) => AlertDialog(
              title: const Text('로그인을 완료하지 못했습니다'),
              content: Text(error.message),
              actions: [
                TextButton(
                  onPressed: () => Navigator.of(dialogContext).pop(),
                  child: const Text('확인'),
                ),
              ],
            ),
          ),
        );
      }
      return null;
    }
  }

  static void _defaultLogDiagnostic(
    String event,
    Object error,
    StackTrace stackTrace,
  ) {
    developer.log(
      event,
      name: 'auth.flow',
      level: 900,
      error: error,
      stackTrace: stackTrace,
    );
  }

  /// 기존 회원의 중요 필수 재동의를 확인한 뒤 선택 동의를 로컬 SDK에 반영
  Future<UserProfile?> _completeRegisteredLogin(
    BuildContext context,
    UserProfile profile,
    int sessionRevision,
  ) async {
    final processing = PersonalDataProcessingConsentService.instance;
    try {
      final pendingDocuments = await authRepository
          .getPendingRequiredConsents();
      if (!processing.isCurrentSession(sessionRevision)) return null;
      if (pendingDocuments.isNotEmpty) {
        if (!context.mounted) {
          return null;
        }
        final agreed = await Navigator.of(context).push<bool>(
          createSlidePageRoute<bool>(
            RequiredReconsentScreen(
              authRepository: authRepository,
              initialDocuments: pendingDocuments,
              onCompleted: () async {
                if (context.mounted) {
                  Navigator.of(context).pop(true);
                }
              },
              onLogout: () async {
                if (!processing.isCurrentSession(sessionRevision)) return;
                await Future.wait([
                  processing.reset(),
                  authRepository.signOut(),
                ]);
                if (context.mounted) {
                  Navigator.of(context).pop(false);
                }
              },
            ),
          ),
        );
        if (agreed != true) {
          return null;
        }
      }
      if (!processing.isCurrentSession(sessionRevision)) return null;
      final request = processing.beginRequest();
      final optionalConsents = await authRepository.getOptionalConsents();
      if (!processing.isCurrentRequest(request)) return null;
      await processing.applyConsents(optionalConsents, request: request);
      if (!processing.isCurrentRequest(request)) return null;
      return profile;
    } on AuthException {
      // SDK 처리 기준을 확인하지 못한 인증 세션의 사용 방지
      if (processing.isCurrentSession(sessionRevision)) {
        await authRepository.signOut();
      }
      rethrow;
    }
  }

  /// 신규 회원의 선택 동의 결정을 서버와 로컬 SDK 상태에 순차 반영
  Future<UserProfile?> _saveOptionalConsents(
    BuildContext context,
    PrivacyConsentSelection selection,
    UserProfile profile,
    AuthProvider provider,
    int sessionRevision,
  ) async {
    final processing = PersonalDataProcessingConsentService.instance;
    var currentProfile = profile;
    try {
      for (final document in selection.optionalDocuments) {
        if (!processing.isCurrentSession(sessionRevision)) return null;
        final request = processing.beginRequest(type: document.type);
        final updated = await authRepository.updateOptionalConsent(
          documentId: document.id,
          agreed: selection.isAgreed(document),
        );
        if (!processing.isCurrentRequest(request)) return null;
        await processing.applyDecision(
          updated.type,
          updated.agreed,
          request: request,
        );
        if (!processing.isCurrentRequest(request)) return null;
        if (updated.type == ConsentType.googleProfile &&
            provider.id == AuthProvider.google.id) {
          try {
            currentProfile = await authRepository.applyGoogleProfileConsent(
              currentProfile: currentProfile,
              agreed: updated.agreed,
            );
            if (!processing.isCurrentRequest(request)) return null;
          } on AuthException {
            if (!processing.isCurrentRequest(request)) return null;
            if (updated.agreed) {
              // Google 권한·동기화 실패 시 처리 근거가 남지 않도록 동의 취소
              await authRepository.updateOptionalConsent(
                documentId: updated.documentId,
                agreed: false,
              );
            }
            rethrow;
          }
        }
      }
    } on AuthException {
      if (!processing.isCurrentSession(sessionRevision)) return null;
      if (context.mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(
            content: Text('선택 동의 상태를 저장하지 못했습니다. 설정에서 다시 시도해 주세요.'),
          ),
        );
      }
    }
    return currentProfile;
  }

  List<ConsentDocument> _documentsForProvider(
    List<ConsentDocument> documents,
    AuthProvider provider,
  ) {
    if (provider.id == AuthProvider.google.id) {
      return documents;
    }
    // Google 계정 접근 동의는 다른 SSO 제공자의 가입 결정에서 제외
    return documents
        .where((document) => document.type != ConsentType.googleProfile)
        .toList(growable: false);
  }
}
