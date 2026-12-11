import 'dart:async';

import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

import '../../core/api/api_client.dart';
import '../../core/api/candidate_api.dart';
import '../../core/models/candidate_models.dart';
import '../../core/sse/live_updates.dart';
import '../../core/sse/sse_event.dart';
import '../../ui/data_widgets.dart';
import '../../ui/page_frame.dart';
import '../../ui/theme.dart';
import '../../ui/widgets.dart';
import 'application_detail_screen.dart';

/// Başvurularım: durum rozetleri ve uyum puanları. Analiz bitince (canlı bildirim) liste kendiliğinden yenilenir.
class ApplicationsTab extends StatefulWidget {
  const ApplicationsTab({super.key});

  @override
  State<ApplicationsTab> createState() => _ApplicationsTabState();
}

class _ApplicationsTabState extends State<ApplicationsTab> {
  final List<Application> _items = [];
  int _page = 0;
  bool _last = true;
  bool _loading = false;
  bool _loadedOnce = false;
  Object? _error;
  StreamSubscription<SseEvent>? _events;

  @override
  void initState() {
    super.initState();
    _events = context.read<LiveUpdates>().events.where((event) => event.isApplicationEvent).listen((_) {
      if (mounted) _load(reset: true);
    });
    _load(reset: true);
  }

  @override
  void dispose() {
    _events?.cancel();
    super.dispose();
  }

  Future<void> _load({required bool reset}) async {
    final page = reset ? 0 : _page + 1;
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final result = await context.read<ApiClient>().myApplications(page: page);
      if (!mounted) return;
      setState(() {
        if (reset) _items.clear();
        _items.addAll(result.content);
        _page = result.page;
        _last = result.last;
        _loadedOnce = true;
      });
    } catch (error) {
      if (mounted) setState(() => _error = error);
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  Future<void> _open(Application application) async {
    await Navigator.of(
      context,
    ).push(MaterialPageRoute<void>(builder: (_) => ApplicationDetailScreen(applicationId: application.id)));
    // Detayda geri çekme veya yeniden analiz yapılmış olabilir
    if (mounted) _load(reset: true);
  }

  @override
  Widget build(BuildContext context) {
    return PageFrame(
      title: 'Başvurularım',
      subtitle: 'Analiz sonuçların, yol haritan ve mülakat pratiğin.',
      onRefresh: () => _load(reset: true),
      children: [
        if (!_loadedOnce && _error == null)
          const Panel(child: LoadingView(label: 'Başvurular yükleniyor'))
        else if (_items.isEmpty && _error != null)
          Panel(
            child: ErrorView(error: _error!, onRetry: () => _load(reset: true)),
          )
        else if (_items.isEmpty)
          const Panel(
            child: EmptyView(
              icon: Icons.assignment_outlined,
              title: 'Henüz başvurun yok',
              message: 'İlanlar sekmesinden bir ilan seçip PDF CV’nle başvurabilirsin.',
            ),
          )
        else ...[
          Card(
            clipBehavior: Clip.antiAlias,
            child: Column(
              children: [
                for (var i = 0; i < _items.length; i++) ...[
                  if (i > 0) const Divider(height: 1, color: AppColors.rule),
                  _ApplicationRow(application: _items[i], onTap: () => _open(_items[i])),
                ],
              ],
            ),
          ),
          if (_error != null) ErrorView(error: _error!, onRetry: () => _load(reset: false)),
          if (!_last)
            OutlinedButton(
              onPressed: _loading ? null : () => _load(reset: false),
              child: Text(_loading ? 'Yükleniyor' : 'Daha fazla başvuru'),
            ),
        ],
      ],
    );
  }
}

class _ApplicationRow extends StatelessWidget {
  const _ApplicationRow({required this.application, required this.onTap});

  final Application application;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final textTheme = Theme.of(context).textTheme;
    return InkWell(
      onTap: onTap,
      child: Padding(
        padding: const EdgeInsets.fromLTRB(16, 14, 12, 14),
        child: Row(
          children: [
            ScoreRing(score: application.aiMatchScore, size: 48, label: 'Uyum puanı'),
            const SizedBox(width: 14),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    application.jobTitle,
                    style: textTheme.titleSmall?.copyWith(fontWeight: FontWeight.w700),
                  ),
                  Text(
                    '${application.companyName} · ${formatDate(application.appliedAt)}',
                    style: textTheme.bodySmall?.copyWith(color: AppColors.inkSoft),
                  ),
                  const SizedBox(height: 6),
                  StatusChip(application.status),
                ],
              ),
            ),
            const Icon(Icons.chevron_right, color: AppColors.inkFaint),
          ],
        ),
      ),
    );
  }
}
