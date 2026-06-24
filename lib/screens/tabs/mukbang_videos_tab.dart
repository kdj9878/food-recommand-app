import 'package:flutter/material.dart';
import 'package:url_launcher/url_launcher.dart';

import '../../models/mukbang_video.dart';
import '../../models/sort_option.dart';
import '../../widgets/media_list_card.dart';
import '../../widgets/sort_option_selector.dart';

/// 먹방 영상을 세로 목록으로 보여주는 탭 콘텐츠입니다.
class MukbangVideosTab extends StatefulWidget {
  /// [videos] 목록을 표시하는 먹방 영상 탭을 만듭니다.
  const MukbangVideosTab({required this.videos, super.key});

  /// 선택한 음식에 대해 표시할 영상 목록입니다.
  final List<MukbangVideo> videos;

  @override
  State<MukbangVideosTab> createState() => _MukbangVideosTabState();
}

class _MukbangVideosTabState extends State<MukbangVideosTab> {
  static const _pageSize = 2;

  SortOption _selectedSortOption = SortOption.latest;
  late final ScrollController _scrollController;
  late int _visibleItemCount;
  bool _isLoadingMore = false;

  bool get _hasMore => _visibleItemCount < widget.videos.length;

  @override
  void initState() {
    super.initState();
    _visibleItemCount = _initialVisibleItemCount(widget.videos.length);
    _scrollController = ScrollController()..addListener(_handleScroll);
  }

  @override
  void didUpdateWidget(covariant MukbangVideosTab oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.videos != widget.videos) {
      _visibleItemCount = _initialVisibleItemCount(widget.videos.length);
    }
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
    final visibleVideos = widget.videos.take(_visibleItemCount).toList();
    _loadMoreIfListCannotScroll();

    return Column(
      children: [
        SortOptionSelector(
          selectedOption: _selectedSortOption,
          onChanged: (option) {
            setState(() {
              _selectedSortOption = option;
              _visibleItemCount = _initialVisibleItemCount(
                widget.videos.length,
              );
            });
          },
        ),
        const SizedBox(height: 12),
        Expanded(
          child: ListView.separated(
            key: const ValueKey('mukbangVideoList'),
            controller: _scrollController,
            physics: const AlwaysScrollableScrollPhysics(),
            padding: const EdgeInsets.only(bottom: 28),
            itemCount: visibleVideos.length + (_isLoadingMore ? 1 : 0),
            separatorBuilder: (_, _) => const SizedBox(height: 12),
            itemBuilder: (context, index) {
              if (index >= visibleVideos.length) {
                return const Padding(
                  padding: EdgeInsets.symmetric(vertical: 10),
                  child: Center(child: CircularProgressIndicator.adaptive()),
                );
              }

              final video = visibleVideos[index];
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
          ),
        ),
      ],
    );
  }

  int _initialVisibleItemCount(int totalCount) {
    if (totalCount < _pageSize) {
      return totalCount;
    }
    return _pageSize;
  }

  void _handleScroll() {
    if (!_scrollController.hasClients || !_hasMore || _isLoadingMore) {
      return;
    }

    final position = _scrollController.position;
    final shouldLoadMore = position.extentAfter < 160;
    if (shouldLoadMore) {
      _loadMore();
    }
  }

  void _loadMoreIfListCannotScroll() {
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted ||
          !_scrollController.hasClients ||
          !_hasMore ||
          _isLoadingMore) {
        return;
      }

      if (_scrollController.position.maxScrollExtent <= 0) {
        _loadMore();
      }
    });
  }

  Future<void> _loadMore() async {
    setState(() {
      _isLoadingMore = true;
    });

    // 현재는 목 데이터에서 다음 페이지를 노출합니다. Spring 연동 시 이 위치에서 API를 호출합니다.
    await Future<void>.delayed(const Duration(milliseconds: 250));

    if (!mounted) {
      return;
    }

    setState(() {
      final nextCount = _visibleItemCount + _pageSize;
      _visibleItemCount = nextCount > widget.videos.length
          ? widget.videos.length
          : nextCount;
      _isLoadingMore = false;
    });
  }

  Future<void> _openVideo(BuildContext context, MukbangVideo video) async {
    final uri = Uri.parse(video.videoUrl);
    final messenger = ScaffoldMessenger.of(context);

    if (await canLaunchUrl(uri)) {
      await launchUrl(uri, mode: LaunchMode.externalApplication);
      return;
    }

    messenger.showSnackBar(const SnackBar(content: Text('영상을 열 수 없습니다.')));
  }
}
