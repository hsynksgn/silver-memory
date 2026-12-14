import 'dart:async';

import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

import '../../core/api/api_client.dart';
import '../../core/api/api_exception.dart';
import '../../core/api/candidate_api.dart';
import '../../core/api/recruiter_api.dart';
import '../../core/files/file_saver.dart';
import '../../core/models/candidate_models.dart';
import '../../core/models/recruiter_models.dart';
import '../../core/sse/live_updates.dart';
import '../../core/sse/sse_event.dart';
import '../../ui/data_widgets.dart';
import '../../ui/page_frame.dart';
import '../../ui/theme.dart';
import '../../ui/widgets.dart';
import '../interview/interview_widgets.dart';

/// Şüpheli puan uyarısı (web ile aynı metin).
const suspiciousHint =
    'Puan, eşleşen yetkinliklerle orantısız yüksek. CV’yi elle kontrol etmeden karar verme.';

/// İK aday ekranı: analiz özeti, proje doğrulama soruları, adayın paylaştığı mülakat raporları, CV'yi indirme
/// ve karar (mülakata çağır / reddet; karar sonradan düzeltilebilir).
class RecruiterApplicationScreen extends StatefulWidget {
  const RecruiterApplicationScreen({super.key, required this.applicationId, required this.jobTitle});

  final int applicationId;
  final String jobTitle;

  @override
  State<RecruiterApplicationScreen> createState() => _RecruiterApplicationScreenState();
}

class _RecruiterApplicationScreenState extends State<RecruiterApplicationScreen> {
  ApplicationDetail? _detail;
  List<InterviewSession> _reports = const [];
  Object? _error;
  String? _message;
  bool _messageIsError = false;
  bool _busy = false;
  bool _downloading = false;
  StreamSubscription<SseEvent>? _events;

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
    final api = context.read<ApiClient>();
    try {
      final detail = await api.myApplication(widget.applicationId);
      // İK yalnızca adayın paylaştığı (tamamlanmış) oturumları görür; backend süzer
      final reports = detail.status.isInterviewable
          ? await api.interviewsFor(detail.id)
          : const <InterviewSession>[];
      if (!mounted) return;
      setState(() {
        _detail = detail;
        _reports = reports.where((session) => session.status == InterviewStatus.completed).toList();
        _error = null;
      });
    } catch (error) {
      if (mounted) setState(() => _error = error);
    }
  }

  Future<void> _run(Future<void> Function(ApiClient api) action, String success) async {
    final api = context.read<ApiClient>();
    setState(() {
      _busy = true;
      _message = null;
    });
    try {
      await action(api);
      if (mounted) {
        setState(() {
          _message = success;
          _messageIsError = false;
        });
      }
    } catch (error) {
      if (mounted) {
        setState(() {
          _message = ApiException.from(error).message;
          _messageIsError = true;
        });
      }
    } finally {
      // Hata durumunda da güncel hâl gösterilir (ör. aday bu arada geri çekti)
      await _load();
      if (mounted) setState(() => _busy = false);
    }
  }

  void _decide(Decision decision) => _run(
    (api) => api.decide(widget.applicationId, decision),
    decision == Decision.shortlist ? 'Aday mülakata çağrıldı.' : 'Başvuru reddedildi.',
  );

  /// Orijinal CV PDF'ini indirir ve kaydetme penceresini açar (Chrome önizlemesinde tarayıcı indirir).
  /// Başkasının başvurusu backend'de 404'tür; mesaj ekranda gösterilir.
  Future<void> _downloadCv() async {
    final api = context.read<ApiClient>();
    final save = context.read<FileSaver>();
    setState(() {
      _downloading = true;
      _message = null;
    });
    try {
      final cv = await api.downloadCv(widget.applicationId);
      final saved = await save(fileName: cv.fileName, bytes: cv.bytes);
      if (mounted && saved) {
        setState(() {
          _message = 'CV kaydedildi (${cv.fileName}).';
          _messageIsError = false;
        });
      }
    } catch (error) {
      if (mounted) {
        setState(() {
          _message = error is ApiException ? error.message : 'CV kaydedilemedi. Lütfen tekrar dene.';
          _messageIsError = true;
        });
      }
    } finally {
      if (mounted) setState(() => _downloading = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final detail = _detail;
    if (detail == null) {
      return PageFrame(
        title: 'Aday',
        eyebrow: widget.jobTitle,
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
    final decisions = Decision.availableFor(detail.status);

    return PageFrame(
      title: detail.candidateFullName ?? 'İsimsiz aday',
      eyebrow: widget.jobTitle,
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
                  '${detail.source.label} · ${formatDate(detail.appliedAt)}',
                  style: const TextStyle(color: Color(0xEBFFFFFF), fontSize: 13),
                ),
                if (detail.candidateEmail != null)
                  SelectableText(
                    detail.candidateEmail!,
                    style: const TextStyle(color: Colors.white, fontSize: 13),
                  ),
              ],
            ),
          ),
        ],
      ),
      bottomBar: decisions.isEmpty
          ? null
          : Row(
              children: [
                for (final decision in decisions) ...[
                  if (decision != decisions.first) const SizedBox(width: 10),
                  Expanded(
                    child: decision == Decision.shortlist
                        ? FilledButton(
                            onPressed: _busy ? null : () => _decide(decision),
                            child: Text(decision.label),
                          )
                        : OutlinedButton(
                            style: OutlinedButton.styleFrom(foregroundColor: AppColors.danger),
                            onPressed: _busy ? null : () => _decide(decision),
                            child: Text(decision.label),
                          ),
                  ),
                ],
              ],
            ),
      children: [
        if (_message != null) MessageBanner(_message!, isError: _messageIsError),
        if (detail.suspiciousScore) const MessageBanner(suspiciousHint),
        ..._statusSection(detail),
        Panel(
          title: 'CV',
          description: 'Adayın yüklediği orijinal PDF.',
          child: OutlinedButton.icon(
            onPressed: _downloading ? null : _downloadCv,
            icon: _downloading
                ? const SizedBox.square(dimension: 18, child: CircularProgressIndicator(strokeWidth: 2))
                : const Icon(Icons.download_outlined),
            label: Text(_downloading ? 'İndiriliyor' : 'CV’yi indir'),
          ),
        ),
        if (detail.aiMatchScore != null) ..._analysis(detail),
        for (final report in _reports) _ReportPanel(session: report),
      ],
    );
  }

  List<Widget> _statusSection(ApplicationDetail detail) => switch (detail.status) {
    ApplicationStatus.processing => [
      const Panel(
        child: Row(
          children: [
            SizedBox.square(dimension: 28, child: CircularProgressIndicator(strokeWidth: 3)),
            SizedBox(width: 14),
            Expanded(
              child: Text('CV analiz ediliyor. Sonuç hazır olunca bu ekran kendiliğinden güncellenir.'),
            ),
          ],
        ),
      ),
    ],
    ApplicationStatus.failed => [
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
                    : () => _run((api) => api.retryAnalysis(detail.id), 'Analiz yeniden başlatıldı.'),
                icon: const Icon(Icons.refresh),
                label: const Text('Analizi yeniden dene'),
              )
            else
              const Text('Deneme hakkı doldu.'),
          ],
        ),
      ),
    ],
    ApplicationStatus.withdrawn => [const MessageBanner('Aday bu başvuruyu geri çekti.', isError: false)],
    _ => const [],
  };

  List<Widget> _analysis(ApplicationDetail detail) {
    final textTheme = Theme.of(context).textTheme;
    return [
      Panel(
        title: 'Değerlendirme',
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            if (detail.summary != null) Text(detail.summary!, style: textTheme.bodyLarge),
            if (detail.aiScoreRationale != null) ...[
              const SizedBox(height: 10),
              Text(detail.aiScoreRationale!, style: textTheme.bodyMedium?.copyWith(color: AppColors.inkSoft)),
            ],
          ],
        ),
      ),
      if (detail.matchedSkills.isNotEmpty)
        Panel(title: 'Eşleşen yetkinlikler', child: SkillChips(detail.matchedSkills, marked: true)),
      if (detail.missingSkills.isNotEmpty)
        Panel(title: 'Eksik yetkinlikler', child: SkillChips(detail.missingSkills, missing: true)),
      if (detail.strengths.isNotEmpty) Panel(title: 'Güçlü yönler', child: BulletList(detail.strengths)),
      if (detail.verificationQuestions.isNotEmpty)
        Panel(
          title: 'Mülakatta sorabileceklerin',
          description: 'CV’deki projelerin gerçekten adaya ait olduğunu doğrulamak için.',
          child: BulletList(detail.verificationQuestions, icon: Icons.help_outline),
        ),
    ];
  }
}

/// Adayın paylaştığı mülakat raporu.
class _ReportPanel extends StatelessWidget {
  const _ReportPanel({required this.session});

  final InterviewSession session;

  @override
  Widget build(BuildContext context) {
    final textTheme = Theme.of(context).textTheme;
    return Panel(
      title: 'Mülakat raporu',
      description: '${formatDate(session.startedAt)} · aday seninle paylaştı',
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Row(
            children: [
              ScoreRing(score: session.overallScore, size: 60, label: 'Mülakat puanı'),
              const SizedBox(width: 14),
              Expanded(child: Text(session.summaryFeedback ?? '', style: textTheme.bodyMedium)),
            ],
          ),
          const SizedBox(height: 10),
          for (final turn in session.turns.where((turn) => turn.isAnswered))
            AnsweredTurnTile(turn: turn, answerLabel: 'Adayın cevabı'),
        ],
      ),
    );
  }
}
