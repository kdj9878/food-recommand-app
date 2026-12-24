import '../l10n/l10n.dart';

import 'package:flutter/material.dart';

import '../app/app_constants.dart';
import 'network_image_view.dart';

/// 썸네일과 게시물 메타데이터를 같은 레이아웃으로 표시하는 목록 카드.
class MediaListCard extends StatelessWidget {
  /// 썸네일, 제목, 작성자, 게시일, 추천 수, 조회수를 가진 카드를 생성
  const MediaListCard({
    required this.thumbnailUrl,
    required this.title,
    required this.authorName,
    required this.dateText,
    required this.likes,
    required this.views,
    this.onTap,
    super.key,
  });

  /// 카드 왼쪽에 표시할 썸네일 URL.
  final String thumbnailUrl;

  /// 카드의 주요 제목.
  final String title;

  /// 크리에이터 또는 사용자 이름.
  final String authorName;

  /// 업로드일 또는 게시일 문구.
  final String dateText;

  /// 추천 수 문구.
  final String likes;

  /// 조회수 문구.
  final String views;

  /// 카드를 눌렀을 때 실행할 동작.
  final VoidCallback? onTap;

  @override
  Widget build(BuildContext context) {
    return Material(
      color: Colors.white,
      shape: RoundedRectangleBorder(
        side: const BorderSide(color: AppColors.border),
        borderRadius: BorderRadius.circular(8),
      ),
      child: InkWell(
        onTap: onTap,
        borderRadius: BorderRadius.circular(8),
        child: ClipRRect(
          borderRadius: BorderRadius.circular(8),
          child: Row(
            children: [
              SizedBox(
                width: 132,
                height: 100,
                child: NetworkImageView(
                  url: thumbnailUrl,
                  semanticLabel: title,
                ),
              ),
              Expanded(
                child: Padding(
                  padding: const EdgeInsets.all(12),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        title,
                        maxLines: 2,
                        overflow: TextOverflow.ellipsis,
                        style: const TextStyle(
                          fontSize: 15,
                          height: 1.3,
                          fontWeight: FontWeight.w900,
                        ),
                      ),
                      const SizedBox(height: 6),
                      Text(
                        '$authorName · $dateText',
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: const TextStyle(
                          color: AppColors.muted,
                          fontSize: 12,
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                      const SizedBox(height: 7),
                      Text(
                        context.l10n.videoStatistics(
                          (likes).toString(),
                          (views).toString(),
                        ),
                        style: const TextStyle(
                          color: AppColors.muted,
                          fontSize: 12,
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                    ],
                  ),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
