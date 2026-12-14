import 'dart:async';

import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

import '../../core/api/api_client.dart';
import '../../core/api/api_exception.dart';
import '../../core/api/candidate_api.dart';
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
import 'recruiter_application_screen.dart';
import 'recruiter_home.dart';

/// Aday listesinin durum süzgeci.
enum _Filter {
  all('Tümü', null),
  waiting('Bekleyen', ApplicationStatus.analyzed),
  shortlisted('Çağrılan', ApplicationStatus.shortlisted),
  rejected('Reddedilen', ApplicationStatus.rejected);

  const _Filter(this.label, this.status);

  final String label;
  final ApplicationStatus? status;
}

/// İK ilan ekranı: istatistikler (ortalama puan, durumlar, puan dağılımı), yüksek puanlı adaylar, ilan bilgileri
/// (yetkinlikler, deneyim, ilan metni) ve düzenleme, ilanı kapatma / yeniden yayına alma. İlana ait bir analiz bitince ekran kendiliğinden yenilenir.
class RecruiterJobScreen extends StatefulWidget {
  const RecruiterJobScreen({super.key, required this.initialJob});

  final Job initialJob;

  @override
  State<RecruiterJobScreen> createState() => _RecruiterJobScreenState();
}

class _RecruiterJobScreenState extends State<RecruiterJobScreen> {
  late Job _job = widget.initialJob;
  JobStats? _stats;
  Object? _statsError;
  _Filter _filter = _Filter.all;
  final List<Application> _applications = [];
  int _page = 0;
  bool _last = true;
  bool _loadingList = false;
  bool _listLoaded = false;
  Object? _listError;
  bool _toggling = false;
  String? _actionError;
  StreamSubscription<SseEvent>? _events;

  int get _jobId => widget.initialJob.id;

  @override
  void initState() {
    super.initState();
    _events = context.read<LiveUpdates>().events.where((event) => event.jobId == _jobId).listen((_) {
      if (mounted) _refresh();
    });
    _refresh();
  }

  @override
  void dispose() {
    _events?.cancel();
    super.dispose();
  }

  Future<void> _refresh() => Future.wait([_loadStats(), _loadApplications(reset: true)]);

  Future<void> _loadStats() async {
    final api = context.read<ApiClient>();
    try {
      final results = await Future.wait<Object>([api.jobStats(_jobId), api.job(_jobId)]);
      if (!mounted) return;
      setState(() {
        _stats = results[0] as JobStats;
        _job = results[1] as Job;
        _statsError = null;
      });
    } catch (error) {
      if (mounted) setState(() => _statsError = error);
    }
  }

  Future<void> _loadApplications({required bool reset}) async {
    final page = reset ? 0 : _page + 1;
    final filter = _filter;
    setState(() {
      _loadingList = true;
      _listError = null;
    });
    try {
      final result = await context.read<ApiClient>().jobApplications(
        _jobId,
        status: filter.status,
        page: page,
      );
      // Bu arada süzgeç değiştiyse eski yanıt yeni listeye karışmasın
      if (!mounted || filter != _filter) return;
      setState(() {
        if (reset) _applications.clear();
        _applications.addAll(result.content);
        _page = result.page;
        _last = result.last;
        _listLoaded = true;
      });
    } catch (error) {
      if (mounted) setState(() => _listError = error);
    } finally {
      if (mounted) setState(() => _loadingList = false);
    }
  }

  void _setFilter(_Filter filter) {
    if (filter == _filter) return;
    setState(() {
      _filter = filter;
      _listLoaded = false;
      _applications.clear();
    });
    _loadApplications(reset: true);
  }

  Future<void> _toggleActive() async {
    final closing = _job.active;
    if (closing) {
      final confirmed = await showDialog<bool>(
        context: context,
        builder: (context) => AlertDialog(
          title: const Text('İlan kapatılsın mı?'),
          content: const Text(
            'Kapalı ilana yeni başvuru alınmaz ve ilan adaylara görünmez. Mevcut başvurular ve kararların kalır; '
            'ilanı istediğin zaman yeniden yayına alabilirsin.',
          ),
          actions: [
            TextButton(onPressed: () => Navigator.pop(context, false), child: const Text('Vazgeç')),
            FilledButton(onPressed: () => Navigator.pop(context, true), child: const Text('İlanı kapat')),
          ],
        ),
      );
      if (confirmed != true || !mounted) return;
    }
    setState(() {
      _toggling = true;
      _actionError = null;
    });
    try {
      final job = await context.read<ApiClient>().setJobActive(_jobId, !closing);
      if (mounted) setState(() => _job = job);
    } catch (error) {
      if (mounted) setState(() => _actionError = ApiException.from(error).message);
    } finally {
      if (mounted) setState(() => _toggling = false);
    }
  }

  Future<void> _edit() async {
    final saved = await Navigator.of(
      context,
    ).push<Job>(MaterialPageRoute(builder: (_) => JobFormScreen(job: _job)));
    if (saved != null && mounted) setState(() => _job = saved);
  }

  Future<void> _open(Application application) async {
    await Navigator.of(context).push(
      MaterialPageRoute<void>(
        builder: (_) => RecruiterApplicationScreen(applicationId: application.id, jobTitle: _job.title),
      ),
    );
    if (mounted) await _refresh();
  }

  @override
  Widget build(BuildContext context) {
    return PageFrame(
      title: _job.title,
      eyebrow: _job.companyName,
      showBack: true,
      onRefresh: _refresh,
      heroExtra: ActiveBadge(active: _job.active, onDark: true),
      bottomBar: OutlinedButton.icon(
        onPressed: _toggling ? null : _toggleActive,
        icon: Icon(_job.active ? Icons.lock_outline : Icons.public),
        label: Text(_job.active ? 'İlanı kapat' : 'Yeniden yayına al'),
      ),
      children: [
        if (_actionError != null) MessageBanner(_actionError!),
        _statsPanel(),
        _candidatesPanel(),
        JobDetailsPanel(job: _job, onEdit: _edit),
      ],
    );
  }

  Widget _statsPanel() {
    final stats = _stats;
    if (stats == null) {
      return Panel(
        child: _statsError != null
            ? ErrorView(error: _statsError!, onRetry: _loadStats)
            : const LoadingView(label: 'İstatistikler yükleniyor'),
      );
    }
    final textTheme = Theme.of(context).textTheme;
    return Panel(
      title: 'İstatistikler',
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Row(
            children: [
              ScoreRing(score: stats.averageScore, size: 72, label: 'Ortalama puan'),
              const SizedBox(width: 16),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text('${stats.total} başvuru', style: textTheme.titleLarge),
                    Text(
                      stats.averageScore == null
                          ? 'Henüz analizi biten başvuru yok'
                          : 'Analizi bitenlerin ortalama puanı',
                      style: textTheme.bodySmall?.copyWith(color: AppColors.inkSoft),
                    ),
                  ],
                ),
              ),
            ],
          ),
          const SizedBox(height: 16),
          Wrap(
            spacing: 8,
            runSpacing: 8,
            children: [
              _CountTile(label: 'Bekleyen', count: stats.count(ApplicationStatus.analyzed)),
              _CountTile(label: 'Çağrılan', count: stats.count(ApplicationStatus.shortlisted)),
              _CountTile(label: 'Reddedilen', count: stats.count(ApplicationStatus.rejected)),
              _CountTile(label: 'Analizde', count: stats.count(ApplicationStatus.processing)),
              if (stats.count(ApplicationStatus.failed) > 0)
                _CountTile(label: 'Başarısız', count: stats.count(ApplicationStatus.failed)),
              if (stats.count(ApplicationStatus.withdrawn) > 0)
                _CountTile(label: 'Geri çekilen', count: stats.count(ApplicationStatus.withdrawn)),
            ],
          ),
          const SizedBox(height: 18),
          Text('Puan dağılımı', style: textTheme.titleSmall?.copyWith(fontWeight: FontWeight.w700)),
          const SizedBox(height: 8),
          ScoreDistribution(stats: stats),
        ],
      ),
    );
  }

  Widget _candidatesPanel() {
    return Panel(
      title: 'Adaylar',
      description: 'Yüksek puan önce. Dokunup analizi gör, mülakata çağır veya reddet.',
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          SingleChildScrollView(
            scrollDirection: Axis.horizontal,
            child: Row(
              children: [
                for (final filter in _Filter.values)
                  Padding(
                    padding: const EdgeInsets.only(right: 8),
                    child: ChoiceChip(
                      label: Text(filter.label),
                      selected: _filter == filter,
                      onSelected: (_) => _setFilter(filter),
                    ),
                  ),
              ],
            ),
          ),
          const SizedBox(height: 8),
          if (!_listLoaded && _listError == null)
            const LoadingView(label: 'Adaylar yükleniyor')
          else if (_applications.isEmpty && _listError != null)
            ErrorView(error: _listError!, onRetry: () => _loadApplications(reset: true))
          else if (_applications.isEmpty)
            EmptyView(
              icon: Icons.people_outline,
              title: _filter == _Filter.all ? 'Henüz başvuru yok' : 'Bu durumda aday yok',
              message: _filter == _Filter.all
                  ? 'Başvurular geldikçe ve analiz bittikçe burada puan sırasıyla görünür.'
                  : 'Başka bir süzgeç seç.',
            )
          else ...[
            for (var i = 0; i < _applications.length; i++) ...[
              if (i > 0) const Divider(height: 1, color: AppColors.rule),
              _CandidateRow(application: _applications[i], onTap: () => _open(_applications[i])),
            ],
            if (_listError != null)
              ErrorView(error: _listError!, onRetry: () => _loadApplications(reset: false)),
            if (!_last)
              OutlinedButton(
                onPressed: _loadingList ? null : () => _loadApplications(reset: false),
                child: Text(_loadingList ? 'Yükleniyor' : 'Daha fazla aday'),
              ),
          ],
        ],
      ),
    );
  }
}

class _CountTile extends StatelessWidget {
  const _CountTile({required this.label, required this.count});

  final String label;
  final int count;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
      decoration: BoxDecoration(color: AppColors.paper, borderRadius: BorderRadius.circular(12)),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            '$count',
            style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 18, color: AppColors.ink),
          ),
          Text(label, style: const TextStyle(fontSize: 12, color: AppColors.inkSoft)),
        ],
      ),
    );
  }
}

/// Puan dağılımı: her aralık için tek ton mavi yatay çubuk ve yanında sayı. Ekran okuyucu her satırı
/// "75-100 puan: 3 başvuru" olarak okur.
class ScoreDistribution extends StatelessWidget {
  const ScoreDistribution({super.key, required this.stats});

  final JobStats stats;

  @override
  Widget build(BuildContext context) {
    final buckets = JobStats.scoreBuckets.reversed.toList();
    final counts = [for (final bucket in buckets) stats.scoreDistribution[bucket] ?? 0];
    final max = counts.fold<int>(0, (a, b) => a > b ? a : b);
    return Column(
      children: [
        for (var i = 0; i < buckets.length; i++)
          Semantics(
            label: '${buckets[i]} puan: ${counts[i]} başvuru',
            excludeSemantics: true,
            child: Padding(
              padding: const EdgeInsets.symmetric(vertical: 3),
              child: Row(
                children: [
                  SizedBox(
                    width: 56,
                    child: Text(buckets[i], style: const TextStyle(fontSize: 12.5, color: AppColors.inkSoft)),
                  ),
                  Expanded(
                    child: LayoutBuilder(
                      builder: (context, constraints) {
                        final fraction = max == 0 ? 0.0 : counts[i] / max;
                        return Stack(
                          children: [
                            Container(
                              height: 14,
                              decoration: BoxDecoration(
                                color: AppColors.ice,
                                borderRadius: BorderRadius.circular(4),
                              ),
                            ),
                            Container(
                              height: 14,
                              width: constraints.maxWidth * fraction,
                              decoration: BoxDecoration(
                                color: AppColors.brand,
                                borderRadius: BorderRadius.circular(4),
                              ),
                            ),
                          ],
                        );
                      },
                    ),
                  ),
                  SizedBox(
                    width: 32,
                    child: Text(
                      '${counts[i]}',
                      textAlign: TextAlign.right,
                      style: const TextStyle(fontWeight: FontWeight.w700, color: AppColors.ink),
                    ),
                  ),
                ],
              ),
            ),
          ),
      ],
    );
  }
}

class _CandidateRow extends StatelessWidget {
  const _CandidateRow({required this.application, required this.onTap});

  final Application application;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final textTheme = Theme.of(context).textTheme;
    return InkWell(
      onTap: onTap,
      child: Padding(
        padding: const EdgeInsets.symmetric(vertical: 12),
        child: Row(
          children: [
            ScoreRing(score: application.aiMatchScore, size: 48, label: 'Uyum puanı'),
            const SizedBox(width: 12),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    application.candidateFullName ?? 'İsimsiz aday',
                    style: textTheme.titleSmall?.copyWith(fontWeight: FontWeight.w700),
                  ),
                  Text(
                    application.source.label,
                    style: textTheme.bodySmall?.copyWith(color: AppColors.inkSoft),
                  ),
                  const SizedBox(height: 6),
                  Wrap(
                    spacing: 6,
                    runSpacing: 4,
                    crossAxisAlignment: WrapCrossAlignment.center,
                    children: [
                      StatusChip(application.status),
                      if (application.suspiciousScore) const SuspiciousTag(),
                    ],
                  ),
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

/// Şüpheli puan etiketi (renk yanında simge ve metin).
class SuspiciousTag extends StatelessWidget {
  const SuspiciousTag({super.key});

  @override
  Widget build(BuildContext context) {
    return const Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        Icon(Icons.warning_amber_rounded, size: 16, color: AppColors.danger),
        SizedBox(width: 4),
        Text(
          'Puanı kontrol et',
          style: TextStyle(color: AppColors.danger, fontSize: 12, fontWeight: FontWeight.w700),
        ),
      ],
    );
  }
}

/// İlan bilgileri: aranan yetkinlikler, en az deneyim ve ilan metni (uzun metin önce kısaltılmış gösterilir).
class JobDetailsPanel extends StatefulWidget {
  const JobDetailsPanel({super.key, required this.job, required this.onEdit});

  final Job job;
  final VoidCallback onEdit;

  @override
  State<JobDetailsPanel> createState() => _JobDetailsPanelState();
}

class _JobDetailsPanelState extends State<JobDetailsPanel> {
  /// Bu uzunluğu aşan ilan metni "Devamını göster" ile açılır.
  static const _previewLength = 400;

  bool _expanded = false;

  @override
  Widget build(BuildContext context) {
    final textTheme = Theme.of(context).textTheme;
    final job = widget.job;
    final long = job.description.length > _previewLength;
    final years = job.minExperienceYears;
    return Panel(
      title: 'İlan bilgileri',
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Text('Aranan yetkinlikler', style: textTheme.titleSmall?.copyWith(fontWeight: FontWeight.w700)),
          const SizedBox(height: 8),
          SkillChips(job.requiredSkills),
          const SizedBox(height: 14),
          Text(
            years == 0 ? 'Deneyim şartı yok' : 'En az $years yıl deneyim',
            style: textTheme.bodyMedium?.copyWith(color: AppColors.inkSoft),
          ),
          const SizedBox(height: 14),
          Text('İlan metni', style: textTheme.titleSmall?.copyWith(fontWeight: FontWeight.w700)),
          const SizedBox(height: 6),
          Text(
            long && !_expanded
                ? '${job.description.substring(0, _previewLength).trimRight()}…'
                : job.description,
            style: textTheme.bodyMedium,
          ),
          if (long)
            Align(
              alignment: Alignment.centerLeft,
              child: TextButton(
                onPressed: () => setState(() => _expanded = !_expanded),
                child: Text(_expanded ? 'Daha az göster' : 'Devamını göster'),
              ),
            ),
          const SizedBox(height: 10),
          OutlinedButton.icon(
            onPressed: widget.onEdit,
            icon: const Icon(Icons.edit_outlined),
            label: const Text('İlanı düzenle'),
          ),
        ],
      ),
    );
  }
}
