import '../../l10n/l10n.dart';
import '../../services/app_language_controller.dart';

import 'package:flutter/material.dart';
import 'package:url_launcher/url_launcher.dart';

import '../../models/mukbang_video.dart';
import '../../models/sort_option.dart';
import '../../widgets/media_list_card.dart';
import '../../widgets/sort_option_selector.dart';

/// 먹방 영상을 세로 목록으로 보여주는 탭 콘텐츠.
class MukbangVideosTab extends StatefulWidget {
  /// [videos] 목록을 표시하는 먹방 영상 탭을 생성
  const MukbangVideosTab({
    required this.videos,
    required this.selectedSortOption,
    required this.isLoading,
    required this.isLoadingMore,
    required this.hasMore,
    required this.onSortChanged,
    required this.onLoadMore,
    required this.onRetry,
    this.errorMessage,
    super.key,
  });

  /// 선택한 음식에 대해 표시할 영상 목록.
  final List<MukbangVideo> videos;

  /// 현재 적용된 정렬 기준.
  final SortOption selectedSortOption;

  /// 최초 영상 목록을 불러오는 중인지 여부.
  final bool isLoading;

  /// 다음 페이지를 불러오는 중인지 여부.
  final bool isLoadingMore;

  /// 다음 페이지가 남아 있는지 여부.
  final bool hasMore;

  /// 영상 목록 조회 실패 메시지.
  final String? errorMessage;

  /// 정렬 기준을 변경.
  final ValueChanged<SortOption> onSortChanged;

  /// 다음 페이지를 조회
  final VoidCallback onLoadMore;

  /// 영상 목록 조회를 다시 시도.
  final VoidCallback onRetry;

  @override
  State<MukbangVideosTab> createState() => _MukbangVideosTabState();
}

class _MukbangVideosTabState extends State<MukbangVideosTab> {
  late final ScrollController _scrollController;

  @override
  void initState() {
    super.initState();
    _scrollController = ScrollController()..addListener(_handleScroll);
  }

  @override
  void dispose() {
    _scrollController
      ..removeListener(_handleScroll)
      ..dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    _loadMoreIfListCannotScroll();

    return Column(
      children: [
        SortOptionSelector(
          selectedOption: widget.selectedSortOption,
          onChanged: widget.onSortChanged,
        ),
        if (AppLanguageController.instance.languageCode == 'ja' &&
            widget.videos.isNotEmpty)
          Padding(
            padding: const EdgeInsets.only(top: 8),
            child: Text(context.l10n.videoOriginalLanguageNotice),
          ),
        const SizedBox(height: 12),
        Expanded(child: _buildContent(context)),
      ],
    );
  }

  Widget _buildContent(BuildContext context) {
    if (widget.isLoading && widget.videos.isEmpty) {
      return const Center(child: CircularProgressIndicator.adaptive());
    }

    if (widget.errorMessage != null && widget.videos.isEmpty) {
      return _MukbangVideosMessage(
        icon: Icons.wifi_off_rounded,
        message: widget.errorMessage!,
        action: FilledButton.icon(
          onPressed: widget.onRetry,
          icon: const Icon(Icons.refresh_rounded),
          label: Text(context.l10n.retry),
        ),
      );
    }

    if (widget.videos.isEmpty) {
      return _MukbangVideosMessage(
        icon: Icons.video_library_outlined,
        message: context.l10n.noVideos,
      );
    }

    return ListView.separated(
      key: const ValueKey('mukbangVideoList'),
      controller: _scrollController,
      physics: const AlwaysScrollableScrollPhysics(),
      padding: const EdgeInsets.only(bottom: 28),
      itemCount: widget.videos.length + (widget.isLoadingMore ? 1 : 0),
      separatorBuilder: (_, _) => const SizedBox(height: 12),
      itemBuilder: (context, index) {
        if (index >= widget.videos.length) {
          return const Padding(
            padding: EdgeInsets.symmetric(vertical: 10),
            child: Center(child: CircularProgressIndicator.adaptive()),
          );
        }

        final video = widget.videos[index];
        return MediaListCard(
          thumbnailUrl: video.thumbnailUrl,
          title: video.title,
          authorName: video.creator,
          dateText: video.uploadedAgo,
          likes: video.likes,
          views: video.views,
          onTap: () => _openVideo(context, video),
        );
      },
    );
  }

  void _handleScroll() {
    if (!_scrollController.hasClients ||
        !widget.hasMore ||
        widget.isLoading ||
        widget.isLoadingMore) {
      return;
    }

    final position = _scrollController.position;
    final shouldLoadMore = position.extentAfter < 160;
    if (shouldLoadMore) {
      widget.onLoadMore();
    }
  }

  void _loadMoreIfListCannotScroll() {
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted ||
          !_scrollController.hasClients ||
          !widget.hasMore ||
          widget.isLoading ||
          widget.isLoadingMore ||
          widget.videos.isEmpty) {
        return;
      }

      if (_scrollController.position.maxScrollExtent <= 0) {
        widget.onLoadMore();
      }
    });
  }

  Future<void> _openVideo(BuildContext context, MukbangVideo video) async {
    final uri = Uri.parse(video.videoUrl);
    final messenger = ScaffoldMessenger.of(context);

    if (await canLaunchUrl(uri)) {
      await launchUrl(uri, mode: LaunchMode.externalApplication);
      return;
    }

    if (!context.mounted) return;
    messenger.showSnackBar(
      SnackBar(content: Text(context.l10n.videoOpenFailed)),
    );
  }
}

class _MukbangVideosMessage extends StatelessWidget {
  const _MukbangVideosMessage({
    required this.icon,
    required this.message,
    this.action,
  });

  final IconData icon;
  final String message;
  final Widget? action;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    return Center(
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 24),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Icon(icon, size: 36, color: theme.colorScheme.outline),
            const SizedBox(height: 12),
            Text(
              message,
              textAlign: TextAlign.center,
              style: theme.textTheme.bodyMedium?.copyWith(
                color: theme.colorScheme.onSurfaceVariant,
                fontWeight: FontWeight.w700,
              ),
            ),
            if (action != null) ...[const SizedBox(height: 14), action!],
          ],
        ),
      ),
    );
  }
}
