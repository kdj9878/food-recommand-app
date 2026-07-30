import 'dart:io';

import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';

/// iOS의 광고 식별자(IDFA)와 추적 권한 상태를 확인합니다.
class AdvertisingIdentifierService {
  AdvertisingIdentifierService._();

  static const _channel = MethodChannel(
    'recommend_food_app/advertising_identifier',
  );

  /// iOS 광고 추적 권한과 식별자 정보를 디버그 로그로 출력
  static Future<void> logCurrentInfo() async {
    if (!Platform.isIOS) {
      return;
    }

    try {
      final info = await _channel.invokeMapMethod<String, Object?>(
        'getAdvertisingInfo',
      );
      debugPrint('iOS 광고 정보: $info');
    } catch (error) {
      debugPrint('iOS 광고 정보를 사용할 수 없습니다: $error');
    }
  }
}
