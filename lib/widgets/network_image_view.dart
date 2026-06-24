import 'package:flutter/material.dart';

/// 네트워크 이미지를 공통 로딩/오류 플레이스홀더와 함께 표시하는 위젯입니다.
class NetworkImageView extends StatelessWidget {
  /// [url] 이미지를 접근성 라벨과 함께 표시합니다.
  const NetworkImageView({
    required this.url,
    required this.semanticLabel,
    super.key,
  });

  /// 불러올 원격 이미지 URL입니다.
  final String url;

  /// 이미지 내용을 설명하는 접근성 라벨입니다.
  final String semanticLabel;

  @override
  Widget build(BuildContext context) {
    return Image.network(
      url,
      fit: BoxFit.cover,
      semanticLabel: semanticLabel,
      loadingBuilder: (context, child, progress) {
        if (progress == null) {
          return child;
        }
        return const ColoredBox(
          color: Color(0xFFDED2C2),
          child: Center(child: CircularProgressIndicator.adaptive()),
        );
      },
      errorBuilder: (context, error, stackTrace) {
        return ColoredBox(
          color: const Color(0xFFDED2C2),
          child: Center(
            child: Icon(
              Icons.restaurant_rounded,
              size: 42,
              color: Theme.of(context).colorScheme.primary,
            ),
          ),
        );
      },
    );
  }
}
