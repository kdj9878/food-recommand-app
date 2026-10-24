import 'package:flutter/material.dart';

/// 네트워크 이미지를 공통 로딩/오류 플레이스홀더와 함께 표시하는 위젯.
///
/// 같은 URL에 대한 Flutter 메모리 캐시 재사용.
/// CDN 무효화만으로 이미 표시한 이미지의 즉시 갱신은 보장되지 않음.
class NetworkImageView extends StatelessWidget {
  /// [url] 이미지를 접근성 라벨과 함께 표시.
  const NetworkImageView({
    required this.url,
    required this.semanticLabel,
    this.fit = BoxFit.cover,
    super.key,
  });

  /// 불러올 원격 이미지 URL.
  final String url;

  /// 이미지 내용을 설명하는 접근성 라벨.
  final String semanticLabel;

  /// 이미지를 주어진 영역에 맞추는 방식.
  final BoxFit fit;

  @override
  Widget build(BuildContext context) {
    return ColoredBox(
      color: const Color(0xFFDED2C2),
      child: Image.network(
        url,
        fit: fit,
        semanticLabel: semanticLabel,
        loadingBuilder: (context, child, progress) {
          if (progress == null) {
            return child;
          }
          return const Center(child: CircularProgressIndicator.adaptive());
        },
        errorBuilder: (context, error, stackTrace) {
          return Center(
            child: Icon(
              Icons.restaurant_rounded,
              size: 42,
              color: Theme.of(context).colorScheme.primary,
            ),
          );
        },
      ),
    );
  }
}
