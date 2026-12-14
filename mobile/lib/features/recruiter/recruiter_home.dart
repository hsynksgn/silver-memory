import 'dart:async';

import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

import '../../core/api/api_client.dart';
import '../../core/api/recruiter_api.dart';
import '../../core/models/candidate_models.dart';
import '../../core/models/recruiter_models.dart';
import '../../core/sse/live_updates.dart';
import '../../core/sse/sse_event.dart';
import '../../ui/data_widgets.dart';
import '../../ui/page_frame.dart';
import '../../ui/theme.dart';
import '../../ui/widgets.dart';
import 'job_form_screen.dart';
import 'recruiter_job_screen.dart';

/// İK ana ekranı: kendi ilanları, yayın durumu ve başvuru sayıları; "Yeni ilan" ile ilan oluşturulur.
/// Toplu CV yükleme, karşılaştırma ve yetenek havuzu web panelindedir (kullanıcı kararı 2026-12-14).
/// Bir analiz veya toplu yükleme bitince liste kendiliğinden yenilenir.
class RecruiterHome extends StatefulWidget {
  const RecruiterHome({super.key});

  @override
  State<RecruiterHome> createState() => _RecruiterHomeState();
}

class _RecruiterHomeState extends State<RecruiterHome> {
  final List<RecruiterJob> _jobs = [];
  int _page = 0;
  bool _last = true;
  bool _loading = false;
  bool _loadedOnce = false;
  Object? _error;
  StreamSubscription<SseEvent>? _events;

  @override
  void initState() {
    super.initState();
    _events = context
        .read<LiveUpdates>()
        .events
        .where((event) => event.isApplicationEvent || event.type == SseEventType.batchCompleted)
        .listen((_) {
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
      final result = await context.read<ApiClient>().myJobs(page: page);
      if (!mounted) return;
      setState(() {
        if (reset) _jobs.clear();
        _jobs.addAll(result.content);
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

  Future<void> _open(RecruiterJob item) async {
    await Navigator.of(
      context,
    ).push(MaterialPageRoute<void>(builder: (_) => RecruiterJobScreen(initialJob: item.job)));
    // İlan kapatılmış veya adaylar hakkında karar verilmiş olabilir
    if (mounted) _load(reset: true);
  }

  /// Yeni ilan formu; ilan yayınlanınca doğrudan ilan ekranı açılır (web'deki gibi).
  Future<void> _create() async {
    final navigator = Navigator.of(context);
    final job = await navigator.push<Job>(MaterialPageRoute(builder: (_) => const JobFormScreen()));
    if (job == null || !mounted) return;
    _load(reset: true);
    await navigator.push(MaterialPageRoute<void>(builder: (_) => RecruiterJobScreen(initialJob: job)));
    if (mounted) _load(reset: true);
  }

  @override
  Widget build(BuildContext context) {
    final open = _jobs.where((item) => item.job.active).length;
    return PageFrame(
      title: 'İlanların',
      subtitle: _loadedOnce && _jobs.isNotEmpty
          ? '$open yayında, ${_jobs.length - open} kapalı ilan'
          : 'İstatistikler ve en yüksek puanlı adaylar.',
      onRefresh: () => _load(reset: true),
      bottomBar: FilledButton.icon(
        onPressed: _create,
        icon: const Icon(Icons.add),
        label: const Text('Yeni ilan'),
      ),
      children: [
        if (!_loadedOnce && _error == null)
          const Panel(child: LoadingView(label: 'İlanlar yükleniyor'))
        else if (_jobs.isEmpty && _error != null)
          Panel(
            child: ErrorView(error: _error!, onRetry: () => _load(reset: true)),
          )
        else if (_jobs.isEmpty)
          const Panel(
            child: EmptyView(
              icon: Icons.work_outline,
              title: 'Henüz ilanın yok',
              message: '"Yeni ilan" ile ilk ilanını yayınla; istatistiklerini ve adaylarını burada görürsün.',
            ),
          )
        else ...[
          for (final item in _jobs) _JobCard(item: item, onTap: () => _open(item)),
          if (_error != null) ErrorView(error: _error!, onRetry: () => _load(reset: false)),
          if (!_last)
            OutlinedButton(
              onPressed: _loading ? null : () => _load(reset: false),
              child: Text(_loading ? 'Yükleniyor' : 'Daha fazla ilan'),
            ),
        ],
      ],
    );
  }
}

class _JobCard extends StatelessWidget {
  const _JobCard({required this.item, required this.onTap});

  final RecruiterJob item;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final textTheme = Theme.of(context).textTheme;
    final job = item.job;
    return Card(
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: onTap,
        child: Padding(
          padding: const EdgeInsets.fromLTRB(16, 14, 10, 14),
          child: Row(
            children: [
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(job.title, style: textTheme.titleMedium?.copyWith(fontWeight: FontWeight.w700)),
                    Text(job.companyName, style: textTheme.bodyMedium?.copyWith(color: AppColors.inkSoft)),
                    const SizedBox(height: 8),
                    // Büyük yazı ayarında dar ekranda tarih alt satıra iner
                    Wrap(
                      spacing: 10,
                      runSpacing: 2,
                      crossAxisAlignment: WrapCrossAlignment.center,
                      children: [
                        ActiveBadge(active: job.active),
                        Text(
                          formatDate(job.createdAt),
                          style: textTheme.bodySmall?.copyWith(color: AppColors.inkFaint),
                        ),
                      ],
                    ),
                  ],
                ),
              ),
              const SizedBox(width: 10),
              Column(
                children: [
                  Text(
                    '${item.applicationCount}',
                    style: textTheme.headlineSmall?.copyWith(
                      color: AppColors.brand,
                      fontWeight: FontWeight.w800,
                    ),
                  ),
                  Text('başvuru', style: textTheme.bodySmall?.copyWith(color: AppColors.inkSoft)),
                ],
              ),
              const Icon(Icons.chevron_right, color: AppColors.inkFaint),
            ],
          ),
        ),
      ),
    );
  }
}

/// İlanın yayın durumu: "Yayında" (yeşil nokta) veya "Kapalı".
class ActiveBadge extends StatelessWidget {
  const ActiveBadge({super.key, required this.active, this.onDark = false});

  final bool active;
  final bool onDark;

  @override
  Widget build(BuildContext context) {
    final color = active ? AppColors.success : (onDark ? Color(0xEBFFFFFF) : AppColors.inkFaint);
    return Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        Container(
          width: 8,
          height: 8,
          decoration: BoxDecoration(color: active ? const Color(0xFF34D399) : color, shape: BoxShape.circle),
        ),
        const SizedBox(width: 6),
        Text(
          active ? 'Yayında' : 'Kapalı',
          style: TextStyle(color: onDark ? Colors.white : color, fontSize: 12.5, fontWeight: FontWeight.w700),
        ),
      ],
    );
  }
}
