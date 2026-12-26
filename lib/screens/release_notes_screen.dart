import '../l10n/l10n.dart';
import '../services/language_aware_state.dart';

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

class _ReleaseNotesScreenState extends State<ReleaseNotesScreen>
    with LanguageAwareState<ReleaseNotesScreen> {
  final List<ReleaseNote> _items = [];
  String? _nextCursor;
  bool _loading = true;
  bool _failed = false;

  @override
  void onLanguageChanged() {
    setState(() {
      _items.clear();
      _nextCursor = null;
      _loading = true;
      _failed = false;
    });
    _load();
  }

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    final generation = contentGeneration;
    try {
      final page = await widget.repository.fetch(cursor: _nextCursor);
      if (!isCurrentContent(generation)) return;
      setState(() {
        final existing = _items.map((item) => item.id).toSet();
        _items.addAll(page.items.where((item) => existing.add(item.id)));
        _nextCursor = page.nextCursor;
        _loading = false;
        _failed = false;
      });
    } catch (_) {
      if (!isCurrentContent(generation)) return;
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
        title: Text(
          context.l10n.releaseNotes,
          style: TextStyle(fontWeight: FontWeight.w900),
        ),
      ),
      body: ListView(
        padding: const EdgeInsets.fromLTRB(18, 8, 18, 28),
        children: [
          if (version != null)
            Padding(
              padding: const EdgeInsets.only(bottom: 16),
              child: Text(context.l10n.currentVersion((version).toString())),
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
                Text(context.l10n.releaseNotesFailed),
                TextButton(
                  onPressed: _loadMore,
                  child: Text(context.l10n.retry),
                ),
              ],
            )
          else if (_items.isEmpty)
            Padding(
              padding: EdgeInsets.all(24),
              child: Center(child: Text(context.l10n.noReleaseNotes)),
            )
          else if (_nextCursor != null)
            TextButton(
              onPressed: _loadMore,
              child: Text(context.l10n.moreReleaseNotes),
            ),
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
          note.appVersion == null
              ? context.l10n.serviceUpdate
              : 'v${note.appVersion}',
          style: const TextStyle(fontWeight: FontWeight.w900),
        ),
        subtitle: Text(
          context.l10n.releaseDate(
            (dateLabel).toString(),
            (note.title).toString(),
          ),
        ),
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
