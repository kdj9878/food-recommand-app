import 'package:flutter/material.dart';

import '../models/auth_provider.dart';
import '../models/consent_type.dart';
import '../models/privacy_consent_selection.dart';
import '../models/sign_up_profile.dart';
import '../models/sso_account.dart';
import '../models/user_profile.dart';
import '../repositories/auth_repository.dart';
import '../repositories/food_repository.dart';
import 'personal_data_processing_consent_service.dart';
import '../screens/privacy_consent_screen.dart';
import '../navigation/slide_page_route.dart';

/// SSO 로그인, 신규 회원가입, 에러 표시를 포함한 인증 화면 흐름을 실행.
class AuthFlow {
  /// 인증 화면 흐름을 생성
  const AuthFlow({required this.authRepository, required this.foodRepository});

  /// 인증 기능을 제공하는 저장소.
  final AuthRepository authRepository;

  /// 추천 음식 옵션을 제공하는 저장소.
  final FoodRepository foodRepository;

  /// [provider] 로그인 결과에 따라 [context]에서 로그인 또는 회원가입을 진행.
  ///
  /// 로그인·가입이 완료되면 회원 프로필을 반환. 취소, 인증 오류 또는 화면이
  /// dispose된 경우 `null`을 반환하며, 신규 가입 완료 후에만
  /// [onRegistrationCompleted]를 호출.
  Future<UserProfile?> signInWithProvider(
    BuildContext context,
    AuthProvider provider, {
    Future<void> Function()? onRegistrationCompleted,
  }) async {
    try {
      final session = await authRepository.signInWithProvider(provider);
      if (!context.mounted) {
        return null;
      }

      if (session.isRegistered) {
        final profile =
            session.userProfile ?? const UserProfile.signedIn(name: '회원');
        return await _continueRegisteredLogin(context, profile);
      }

      final documents = await authRepository.getConsentDocuments();
      final requiredDocumentIds = documents
          .where((document) => document.required)
          .map((document) => document.id)
          .toList(growable: false);
      if (requiredDocumentIds.isEmpty) {
        throw const AuthException('현재 필수 개인정보 동의 문서를 불러올 수 없습니다.');
      }
      final optionalDocuments = documents
          .where((document) => !document.required)
          .toList(growable: false);
      if (!context.mounted) {
        return null;
      }

      final profile = await authRepository.signUp(
        SignUpProfile(
          account: session.account,
          name: _memberName(session.account),
          requiredConsentDocumentIds: requiredDocumentIds,
        ),
      );
      if (!context.mounted) {
        return null;
      }

      final consentSelection = optionalDocuments.isEmpty
          ? const PrivacyConsentSelection(
              documents: [],
              selectedDocumentIds: {},
            )
          : await Navigator.of(context).push<PrivacyConsentSelection>(
                  createSlidePageRoute<PrivacyConsentSelection>(
                    PrivacyConsentScreen(
                      consentRepository: authRepository,
                      initialDocuments: optionalDocuments,
                      mode: PrivacyConsentScreenMode.optional,
                    ),
                  ),
                ) ??
                PrivacyConsentSelection(
                  documents: optionalDocuments,
                  selectedDocumentIds: const {},
                );
      if (!context.mounted) {
        return null;
      }

      final updatedProfile = await _saveOptionalConsents(
        context,
        consentSelection,
        profile,
      );
      await onRegistrationCompleted?.call();
      return updatedProfile;
    } on AuthException catch (error) {
      if (context.mounted) {
        ScaffoldMessenger.of(
          context,
        ).showSnackBar(SnackBar(content: Text(error.message)));
      }
      return null;
    }
  }

  /// SSO 표시 이름을 앱 이름 제한에 맞춘 가입 이름.
  String _memberName(SsoAccount account) {
    final displayName = account.displayName?.trim();
    final emailName = account.email.split('@').first.trim();
    final candidate = displayName != null && displayName.isNotEmpty
        ? displayName
        : emailName.isNotEmpty
        ? emailName
        : '회원';
    return candidate.length <= 10 ? candidate : candidate.substring(0, 10);
  }

  Future<UserProfile?> _continueRegisteredLogin(
    BuildContext context,
    UserProfile profile,
  ) async {
    try {
      final pending = await authRepository.getPendingRequiredConsents();
      if (!context.mounted) {
        return null;
      }
      if (pending.isNotEmpty) {
        final selection = await Navigator.of(context)
            .push<PrivacyConsentSelection>(
              createSlidePageRoute<PrivacyConsentSelection>(
                PrivacyConsentScreen(
                  consentRepository: authRepository,
                  initialDocuments: pending,
                ),
              ),
            );
        if (!context.mounted || selection == null) {
          await authRepository.signOut();
          return null;
        }
        await authRepository.agreeToRequiredConsents(
          selection.requiredDocumentIds,
        );
      }
      final optionalConsents = await authRepository.getOptionalConsents();
      await PersonalDataProcessingConsentService.instance.applyConsents(
        optionalConsents,
      );
      return profile;
    } on AuthException {
      // 현재 필수 동의 확인 실패 후 생성된 인증 세션을 통한 서비스 우회 방지
      await authRepository.signOut();
      rethrow;
    }
  }

  Future<UserProfile> _saveOptionalConsents(
    BuildContext context,
    PrivacyConsentSelection selection,
    UserProfile profile,
  ) async {
    var currentProfile = profile;
    try {
      for (final document in selection.optionalDocuments) {
        final updated = await authRepository.updateOptionalConsent(
          documentId: document.id,
          agreed: selection.isAgreed(document),
        );
        await PersonalDataProcessingConsentService.instance.applyDecision(
          updated.type,
          updated.agreed,
        );
        if (updated.type == ConsentType.googleProfile) {
          try {
            currentProfile = await authRepository.applyGoogleProfileConsent(
              currentProfile: currentProfile,
              agreed: updated.agreed,
            );
          } on AuthException {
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
}
