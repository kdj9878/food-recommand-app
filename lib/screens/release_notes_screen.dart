import 'package:flutter/material.dart';

import '../app/app_constants.dart';
import '../models/app_client_metadata.dart';
import '../models/release_note.dart';
import '../repositories/release_notes_repository.dart';
import '../widgets/section_card.dart';

/// 각 업데이트를 눌러 상세 변경을 펼쳐 보는 공개 내역 화면
class ReleaseNotesScreen extends StatefulWidget {
  /// 첫 페이지를 조회하고, 추가 조회와 실패 시 재시도를 제공하는 화면 생성
  const ReleaseNotesScreen({
    this.repository = const ApiReleaseNotesRepository(),
    super.key,
  });

  /// 공개 내역을 조회하는 저장소
  final ReleaseNotesRepository repository;

  @override
  State<ReleaseNotesScreen> createState() => _ReleaseNotesScreenState();
}

class _ReleaseNotesScreenState extends State<ReleaseNotesScreen> {
  final List<ReleaseNote> _items = [];
  String? _nextCursor;
  bool _loading = true;
  bool _failed = false;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    try {
      final page = await widget.repository.fetch(cursor: _nextCursor);
      if (!mounted) return;
      setState(() {
        final existing = _items.map((item) => item.id).toSet();
        _items.addAll(page.items.where((item) => existing.add(item.id)));
        _nextCursor = page.nextCursor;
        _loading = false;
        _failed = false;
      });
    } catch (_) {
      if (!mounted) return;
      setState(() {
        _loading = false;
        _failed = true;
      });
    }
  }

  void _loadMore() {
    if (_loading) return;
    setState(() {
      _loading = true;
      _failed = false;
    });
    _load();
  }

  @override
  Widget build(BuildContext context) {
    final version = AppClientMetadata.current?.version;
    return Scaffold(
      backgroundColor: AppColors.background,
      appBar: AppBar(
        backgroundColor: AppColors.background,
        title: const Text(
          '업데이트 내역',
          style: TextStyle(fontWeight: FontWeight.w900),
        ),
      ),
      body: ListView(
        padding: const EdgeInsets.fromLTRB(18, 8, 18, 28),
        children: [
          if (version != null)
            Padding(
              padding: const EdgeInsets.only(bottom: 16),
              child: Text('현재 앱 버전 $version'),
            ),
          for (final item in _items)
            Padding(
              key: ValueKey(item.id),
              padding: const EdgeInsets.only(bottom: 14),
              child: _ReleaseNoteCard(note: item),
            ),
          if (_loading)
            const Padding(
              padding: EdgeInsets.all(24),
              child: Center(child: CircularProgressIndicator()),
            )
          else if (_failed)
            Column(
              children: [
                const Text('업데이트 내역을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.'),
                TextButton(onPressed: _loadMore, child: const Text('다시 시도')),
              ],
            )
          else if (_items.isEmpty)
            const Padding(
              padding: EdgeInsets.all(24),
              child: Center(child: Text('아직 등록된 업데이트 내역이 없어요.')),
            )
          else if (_nextCursor != null)
            TextButton(onPressed: _loadMore, child: const Text('이전 업데이트 더 보기')),
        ],
      ),
    );
  }
}

class _ReleaseNoteCard extends StatelessWidget {
  const _ReleaseNoteCard({required this.note});

  final ReleaseNote note;

  @override
  Widget build(BuildContext context) {
    // 기기 시간대와 무관하게 한국 서비스의 공개 날짜 표시
    final date = note.publishedAt.toUtc().add(const Duration(hours: 9));
    final dateLabel =
        '${date.year}.${date.month.toString().padLeft(2, '0')}.${date.day.toString().padLeft(2, '0')}';
    return SectionCard(
      child: ExpansionTile(
        key: PageStorageKey('release-note-${note.id}'),
        tilePadding: EdgeInsets.zero,
        shape: const Border(),
        collapsedShape: const Border(),
        title: Text(
          note.appVersion == null ? '서비스 업데이트' : 'v${note.appVersion}',
          style: const TextStyle(fontWeight: FontWeight.w900),
        ),
        subtitle: Text('내역 공개일 $dateLabel\n${note.title}'),
        children: [
          for (final change in note.changes)
            Padding(
              padding: const EdgeInsets.only(bottom: 12),
              child: Align(
                alignment: Alignment.centerLeft,
                child: Text('[${change.label}] ${change.description}'),
              ),
            ),
        ],
      ),
    );
  }
}
