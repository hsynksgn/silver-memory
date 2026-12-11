import 'dart:async';

import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

import '../../core/api/api_client.dart';
import '../../core/api/api_exception.dart';
import '../../core/api/candidate_api.dart';
import '../../core/models/candidate_models.dart';
import '../../core/session/roadmap_progress_store.dart';
import '../../core/session/session_controller.dart';
import '../../core/sse/live_updates.dart';
import '../../core/sse/sse_event.dart';
import '../../ui/data_widgets.dart';
import '../../ui/page_frame.dart';
import '../../ui/theme.dart';
import '../../ui/widgets.dart';
import 'interview_screen.dart';

/// Başvuru detayı: analiz sonucu, 4 haftalık yol haritası (kartlar, ilerleme cihazda), mülakat simülasyonu ve
/// geri çekme. Analiz sürerken canlı bildirim gelince ekran kendiliğinden yenilenir.
class ApplicationDetailScreen extends StatefulWidget {
  const ApplicationDetailScreen({super.key, required this.applicationId, this.justApplied = false});

  final int applicationId;

  /// Başvurudan hemen sonra açıldıysa bilgilendirme gösterilir.
  final bool justApplied;

  @override
  State<ApplicationDetailScreen> createState() => _ApplicationDetailScreenState();
}

class _ApplicationDetailScreenState extends State<ApplicationDetailScreen> {
  ApplicationDetail? _detail;
  List<InterviewSession> _sessions = const [];
  Set<int> _doneWeeks = {};
  Object? _error;
  String? _actionError;
  bool _busy = false;
  StreamSubscription<SseEvent>? _events;

  int get _userId => context.read<SessionController>().user?.id ?? 0;

  @override
  void initState() {
    super.initState();
    _events = context
        .read<LiveUpdates>()
        .events
        .where((event) => event.isApplicationEvent && event.applicationId == widget.applicationId)
        .listen((_) {
          if (mounted) _load();
        });
    _load();
  }

  @override
  void dispose() {
    _events?.cancel();
    super.dispose();
  }

  Future<void> _load() async {
    setState(() => _error = null);
    final api = context.read<ApiClient>();
    final progress = context.read<RoadmapProgressStore>();
    final userId = _userId;
    try {
      final detail = await api.myApplication(widget.applicationId);
      // Mülakat oturumları yalnızca analizi bitmiş ya da geri çekilmiş (paylaşılmış rapor) başvurularda vardır
      final needsSessions = detail.status.isInterviewable || detail.status == ApplicationStatus.withdrawn;
      final sessions = needsSessions ? await api.interviewsFor(detail.id) : const <InterviewSession>[];
      final done = await progress.read(userId, detail.id);
      if (!mounted) return;
      setState(() {
        _detail = detail;
        _sessions = sessions;
        _doneWeeks = done;
      });
    } catch (error) {
      if (mounted) setState(() => _error = error);
    }
  }

  /// Eylemi çalıştırır; hata ekranın üstünde gösterilir, başarıda veri tazelenir.
  Future<void> _run(Future<void> Function() action) async {
    setState(() {
      _busy = true;
      _actionError = null;
    });
    try {
      await action();
      await _load();
    } catch (error) {
      if (!mounted) return;
      setState(() => _actionError = ApiException.from(error).message);
      // Durum başka yerden değişmiş olabilir (ör. İK karar verdi): güncel hâli göster
      await _load();
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _withdraw() async {
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: const Text('Başvuru geri çekilsin mi?'),
        content: const Text(
          'Geri çektiğin başvuru değerlendirilmez. Bu işlem geri alınamaz ve aynı ilana yeniden başvuramazsın.',
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(context, false), child: const Text('Vazgeç')),
          FilledButton(
            style: FilledButton.styleFrom(backgroundColor: AppColors.danger),
            onPressed: () => Navigator.pop(context, true),
            child: const Text('Geri çek'),
          ),
        ],
      ),
    );
    if (confirmed != true || !mounted) return;
    final api = context.read<ApiClient>();
    await _run(() => api.withdraw(widget.applicationId));
  }

  Future<void> _startInterview() async {
    final api = context.read<ApiClient>();
    final navigator = Navigator.of(context);
    setState(() {
      _busy = true;
      _actionError = null;
    });
    try {
      final session = await api.startInterview(widget.applicationId);
      if (!mounted) return;
      setState(() => _busy = false);
      await navigator.push(MaterialPageRoute<void>(builder: (_) => InterviewScreen(initialSession: session)));
    } catch (error) {
      // Ör. 409: başka cihazda başlatıldı. Liste yenilenir; "Başlat" yerine "Yarım kalan mülakata dön" çıkar
      if (mounted) setState(() => _actionError = ApiException.from(error).message);
    } finally {
      if (mounted) {
        setState(() => _busy = false);
        await _load();
      }
    }
  }

  Future<void> _openInterview(InterviewSession session) async {
    await Navigator.of(
      context,
    ).push(MaterialPageRoute<void>(builder: (_) => InterviewScreen(initialSession: session)));
    if (mounted) await _load();
  }

  Future<void> _toggleWeek(int week, bool done) async {
    final detail = _detail;
    if (detail == null) return;
    final weeks = {..._doneWeeks};
    done ? weeks.add(week) : weeks.remove(week);
    setState(() => _doneWeeks = weeks);
    await context.read<RoadmapProgressStore>().write(_userId, detail.id, weeks);
  }

  @override
  Widget build(BuildContext context) {
    final detail = _detail;
    if (detail == null) {
      return PageFrame(
        title: 'Başvuru',
        showBack: true,
        children: [
          Panel(
            child: _error != null
                ? ErrorView(error: _error!, onRetry: _load)
                : const LoadingView(label: 'Başvuru yükleniyor'),
          ),
        ],
      );
    }

    return PageFrame(
      title: detail.jobTitle,
      eyebrow: detail.companyName,
      showBack: true,
      onRefresh: _load,
      heroExtra: Row(
        children: [
          ScoreRing(score: detail.aiMatchScore, size: 72, onDark: true, label: 'Uyum puanı'),
          const SizedBox(width: 14),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                StatusChip(detail.status),
                const SizedBox(height: 6),
                Text(
                  '${formatDate(detail.appliedAt)} tarihinde başvurdun',
                  style: const TextStyle(color: Color(0xEBFFFFFF), fontSize: 13),
                ),
              ],
            ),
          ),
        ],
      ),
      children: [
        if (_actionError != null) MessageBanner(_actionError!),
        ..._statusSection(detail),
        if (detail.aiMatchScore != null) ..._analysisSection(detail),
        if (detail.roadmap.isNotEmpty) _roadmapSection(detail),
        if (_interviewSectionVisible(detail)) _interviewSection(detail),
        if (detail.status.canWithdraw)
          Padding(
            padding: const EdgeInsets.only(top: 4, bottom: 8),
            child: TextButton.icon(
              style: TextButton.styleFrom(foregroundColor: AppColors.danger),
              onPressed: _busy ? null : _withdraw,
              icon: const Icon(Icons.undo),
              label: const Text('Başvuruyu geri çek'),
            ),
          ),
      ],
    );
  }

  List<Widget> _statusSection(ApplicationDetail detail) {
    switch (detail.status) {
      case ApplicationStatus.processing:
        return [
          Panel(
            child: Row(
              children: [
                const SizedBox.square(dimension: 28, child: CircularProgressIndicator(strokeWidth: 3)),
                const SizedBox(width: 14),
                Expanded(
                  child: Text(
                    widget.justApplied
                        ? 'Başvurun alındı. CV’ni bu ilana göre okuyoruz; sonuç hazır olunca bu ekran kendiliğinden güncellenir.'
                        : 'CV’ni bu ilana göre okuyoruz. Sonuç hazır olunca bu ekran kendiliğinden güncellenir.',
                  ),
                ),
              ],
            ),
          ),
        ];
      case ApplicationStatus.failed:
        return [
          Panel(
            title: 'Analiz tamamlanamadı',
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                MessageBanner(detail.errorMessage ?? 'CV analiz edilemedi.'),
                const SizedBox(height: 12),
                if (detail.canRetryAnalysis)
                  FilledButton.icon(
                    onPressed: _busy
                        ? null
                        : () {
                            final api = context.read<ApiClient>();
                            _run(() => api.retryAnalysis(detail.id));
                          },
                    icon: const Icon(Icons.refresh),
                    label: const Text('Analizi yeniden dene'),
                  )
                else
                  const Text('Deneme hakkın doldu. Başvurunu geri çekebilirsin.'),
              ],
            ),
          ),
        ];
      case ApplicationStatus.shortlisted:
        return [
          const MessageBanner(
            'İK seni mülakata çağırdı. Aşağıdan mülakat pratiği yapabilirsin.',
            isError: false,
          ),
        ];
      case ApplicationStatus.rejected:
        return [
          const MessageBanner(
            'Bu başvuru olumsuz sonuçlandı. Yol haritan ve analizin burada kalmaya devam eder.',
            isError: false,
          ),
        ];
      case ApplicationStatus.withdrawn:
        return [const MessageBanner('Bu başvuruyu geri çektin.', isError: false)];
      case ApplicationStatus.analyzed:
        return const [];
    }
  }

  List<Widget> _analysisSection(ApplicationDetail detail) {
    final textTheme = Theme.of(context).textTheme;
    return [
      Panel(
        title: 'Neden bu puan',
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            if (detail.aiScoreRationale != null) Text(detail.aiScoreRationale!, style: textTheme.bodyLarge),
            if (detail.summary != null) ...[
              const SizedBox(height: 10),
              Text(detail.summary!, style: textTheme.bodyMedium?.copyWith(color: AppColors.inkSoft)),
            ],
          ],
        ),
      ),
      if (detail.matchedSkills.isNotEmpty)
        Panel(title: 'Eşleşen yetkinliklerin', child: SkillChips(detail.matchedSkills, marked: true)),
      if (detail.missingSkills.isNotEmpty)
        Panel(
          title: 'Eksik yetkinlikler',
          description: 'Yol haritan bunları kapatmak için hazırlandı.',
          child: SkillChips(detail.missingSkills, missing: true),
        ),
      if (detail.strengths.isNotEmpty) Panel(title: 'Güçlü yönlerin', child: BulletList(detail.strengths)),
    ];
  }

  Widget _roadmapSection(ApplicationDetail detail) {
    final total = detail.roadmap.length;
    final done = detail.roadmap.where((week) => _doneWeeks.contains(week.weekNumber)).length;
    return Panel(
      title: '4 haftalık yol haritan',
      description: 'Bitirdiğin haftayı işaretle; ilerlemen bu cihazda saklanır.',
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Semantics(
            label: '$total haftadan $done hafta tamamlandı',
            excludeSemantics: true,
            child: Row(
              children: [
                Expanded(
                  child: ClipRRect(
                    borderRadius: BorderRadius.circular(99),
                    child: LinearProgressIndicator(
                      value: total == 0 ? 0 : done / total,
                      minHeight: 8,
                      backgroundColor: AppColors.ice,
                    ),
                  ),
                ),
                const SizedBox(width: 10),
                Text('$done/$total hafta', style: const TextStyle(fontWeight: FontWeight.w700)),
              ],
            ),
          ),
          const SizedBox(height: 14),
          for (final week in detail.roadmap)
            _WeekCard(
              week: week,
              done: _doneWeeks.contains(week.weekNumber),
              onChanged: (value) => _toggleWeek(week.weekNumber, value),
            ),
        ],
      ),
    );
  }

  bool _interviewSectionVisible(ApplicationDetail detail) {
    if (detail.status.isInterviewable) return true;
    // Geri çekilmiş başvuruda yalnızca tamamlanmış raporlar (paylaşımı kaldırabilmek için)
    return detail.status == ApplicationStatus.withdrawn &&
        _sessions.any((session) => session.status == InterviewStatus.completed);
  }

  Widget _interviewSection(ApplicationDetail detail) {
    final withdrawn = detail.status == ApplicationStatus.withdrawn;
    final now = DateTime.now();
    final visible = withdrawn
        ? _sessions.where((session) => session.status == InterviewStatus.completed).toList()
        : _sessions;
    final active = _sessions.where((session) => session.isActiveAt(now)).firstOrNull;
    final remaining = InterviewSession.maxSessionsPerApplication - _sessions.length;

    Widget? control;
    if (!withdrawn) {
      if (active != null) {
        control = FilledButton.icon(
          onPressed: () => _openInterview(active),
          icon: const Icon(Icons.play_arrow),
          label: const Text('Yarım kalan mülakata dön'),
        );
      } else if (remaining <= 0) {
        control = const Text('Bu başvuru için mülakat hakkını doldurdun.');
      } else {
        control = Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            FilledButton.icon(
              onPressed: _busy ? null : _startInterview,
              icon: _busy
                  ? const SizedBox.square(
                      dimension: 18,
                      child: CircularProgressIndicator(strokeWidth: 2, color: Colors.white),
                    )
                  : const Icon(Icons.record_voice_over_outlined),
              label: Text(_busy ? 'İlk soru hazırlanıyor' : 'Mülakat simülasyonunu başlat'),
            ),
            const SizedBox(height: 6),
            Text(
              '$remaining oturum hakkın var',
              textAlign: TextAlign.center,
              style: const TextStyle(color: AppColors.inkSoft, fontSize: 13),
            ),
          ],
        );
      }
    }

    return Panel(
      title: withdrawn ? 'Mülakat raporların' : 'Mülakat simülasyonu',
      description: withdrawn
          ? 'Paylaştığın raporlar İK’ya görünmeye devam eder. Paylaşımı kaldırmak için raporu aç.'
          : 'CV’ndeki projelere ve bu ilana göre beş teknik soru. Her cevabını puanlar, eksik kalanı söyler; iyi cevap '
                'verdikçe sorular zorlaşır. Oturum 60 dakika açık kalır.',
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          ?control,
          if (visible.isNotEmpty) ...[
            const SizedBox(height: 12),
            for (final session in visible)
              _SessionRow(session: session, now: now, onTap: () => _openInterview(session)),
          ],
        ],
      ),
    );
  }
}

class _WeekCard extends StatelessWidget {
  const _WeekCard({required this.week, required this.done, required this.onChanged});

  final RoadmapWeek week;
  final bool done;
  final ValueChanged<bool> onChanged;

  @override
  Widget build(BuildContext context) {
    final textTheme = Theme.of(context).textTheme;
    return Container(
      margin: const EdgeInsets.only(bottom: 10),
      decoration: BoxDecoration(
        color: done ? AppColors.ice : AppColors.sheet,
        borderRadius: BorderRadius.circular(14),
        border: Border.all(color: done ? AppColors.brand.withValues(alpha: 0.4) : AppColors.rule),
      ),
      padding: const EdgeInsets.fromLTRB(14, 12, 6, 12),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Container(
            width: 36,
            height: 36,
            alignment: Alignment.center,
            decoration: BoxDecoration(shape: BoxShape.circle, color: done ? AppColors.brand : AppColors.ice),
            child: done
                ? const Icon(Icons.check, color: Colors.white, size: 20)
                : Text(
                    '${week.weekNumber}',
                    style: const TextStyle(fontWeight: FontWeight.w800, color: AppColors.brand),
                  ),
          ),
          const SizedBox(width: 12),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  '${week.weekNumber}. hafta',
                  style: textTheme.labelMedium?.copyWith(color: AppColors.inkSoft),
                ),
                Text(week.focusTopic, style: textTheme.titleSmall?.copyWith(fontWeight: FontWeight.w700)),
                const SizedBox(height: 6),
                Text(week.actionableTask),
                const SizedBox(height: 6),
                Text(
                  'Hedef: ${week.expectedOutcome}',
                  style: textTheme.bodySmall?.copyWith(color: AppColors.inkSoft),
                ),
              ],
            ),
          ),
          Checkbox(
            value: done,
            onChanged: (value) => onChanged(value ?? false),
            semanticLabel: '${week.weekNumber}. haftayı tamamladım',
          ),
        ],
      ),
    );
  }
}

class _SessionRow extends StatelessWidget {
  const _SessionRow({required this.session, required this.now, required this.onTap});

  final InterviewSession session;
  final DateTime now;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final completed = session.status == InterviewStatus.completed;
    // Süresi geçmiş ama backend'in henüz kapatmadığı oturum "süresi doldu" görünür
    final statusText = session.status == InterviewStatus.inProgress && !session.isActiveAt(now)
        ? InterviewStatus.expired.label
        : session.status.label;
    final shareText = completed
        ? (session.sharedWithRecruiter ? ', İK ile paylaşıldı' : ', paylaşılmadı')
        : '';
    final canOpen = completed || session.isActiveAt(now);
    return ListTile(
      contentPadding: EdgeInsets.zero,
      leading: completed
          ? ScoreRing(score: session.overallScore, size: 40, label: 'Mülakat puanı')
          : const Icon(Icons.timelapse, color: AppColors.inkFaint),
      title: Text(formatDate(session.startedAt), style: const TextStyle(fontWeight: FontWeight.w600)),
      subtitle: Text('$statusText$shareText'),
      trailing: canOpen ? const Icon(Icons.chevron_right) : null,
      onTap: canOpen ? onTap : null,
    );
  }
}
