import 'dart:async';

import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

import '../../core/api/api_client.dart';
import '../../core/api/api_exception.dart';
import '../../core/api/candidate_api.dart';
import '../../core/models/candidate_models.dart';
import '../../ui/data_widgets.dart';
import '../../ui/page_frame.dart';
import '../../ui/theme.dart';
import '../../ui/widgets.dart';
import '../interview/interview_widgets.dart';

/// Backend `SubmitAnswerRequest` cevap sınırı.
const maxAnswerLength = 5000;

/// Mobil teknik mülakat: sırayla beş soru, her cevaptan sonra puan ve geri bildirim kartı, sonunda rapor ve İK ile
/// paylaşma. Soru süresi sunucudaki soru zamanından hesaplanır (ekran kapanıp açılsa da doğru kalır).
class InterviewScreen extends StatefulWidget {
  const InterviewScreen({super.key, required this.initialSession});

  final InterviewSession initialSession;

  @override
  State<InterviewScreen> createState() => _InterviewScreenState();
}

class _InterviewScreenState extends State<InterviewScreen> {
  late InterviewSession _session = widget.initialSession;
  final _answer = TextEditingController();

  /// Az önce değerlendirilen tur: geri bildirim kartı gösterilirken bir sonraki soru beklemede tutulur.
  InterviewTurn? _feedback;
  bool _submitting = false;
  bool _sharing = false;
  String? _error;
  Timer? _clock;

  @override
  void initState() {
    super.initState();
    _answer.addListener(() => setState(() {}));
    // Kalan süre göstergesi dakikada bir güncellenir
    _clock = Timer.periodic(const Duration(seconds: 30), (_) {
      if (mounted) setState(() {});
    });
    // Listeden açılan özet kayıtta turlar eksik olabilir: tam hâli alınır
    WidgetsBinding.instance.addPostFrameCallback((_) => _reload());
  }

  @override
  void dispose() {
    _clock?.cancel();
    _answer.dispose();
    super.dispose();
  }

  Future<void> _reload() async {
    try {
      final session = await context.read<ApiClient>().interview(_session.id);
      if (mounted) setState(() => _session = session);
    } catch (error) {
      if (mounted) setState(() => _error = ApiException.from(error).message);
    }
  }

  Future<void> _submit(InterviewTurn turn) async {
    final answer = _answer.text.trim();
    if (answer.isEmpty) return setState(() => _error = 'Cevap boş olamaz.');
    setState(() {
      _submitting = true;
      _error = null;
    });
    final asked = turn.askedAt;
    final seconds = asked == null ? 0 : DateTime.now().difference(asked).inSeconds.clamp(0, 86400);
    try {
      final result = await context.read<ApiClient>().submitAnswer(
        _session.id,
        turnNumber: turn.turnNumber,
        answer: answer,
        timeSpentSeconds: seconds,
      );
      if (!mounted) return;
      setState(() {
        _session = result.applyTo(_session);
        _feedback = result.evaluatedTurn;
        _answer.clear();
      });
      // Oturum bitti: rapor özeti ayrıca hesaplanır, tam oturum yeniden okunur
      if (result.sessionStatus != InterviewStatus.inProgress) await _reload();
    } catch (error) {
      if (!mounted) return;
      final exception = ApiException.from(error);
      setState(() => _error = exception.message);
      // Tur başka yerden cevaplanmış veya süre dolmuş: güncel hâli göster (yazılan cevap korunur)
      if (exception.status == 409) await _reload();
    } finally {
      if (mounted) setState(() => _submitting = false);
    }
  }

  Future<void> _share(bool shared) async {
    setState(() {
      _sharing = true;
      _error = null;
    });
    try {
      final session = await context.read<ApiClient>().shareInterview(_session.id, shared);
      if (mounted) setState(() => _session = session);
    } catch (error) {
      if (mounted) setState(() => _error = ApiException.from(error).message);
    } finally {
      if (mounted) setState(() => _sharing = false);
    }
  }

  Future<bool> _confirmLeave() async {
    final leave = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: const Text('Cevabın gönderilmedi'),
        content: const Text(
          'Çıkarsan yazdığın cevap silinir. Oturum açık kalır, süresi dolmadan geri dönebilirsin.',
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(context, false), child: const Text('Yazmaya devam et')),
          FilledButton(onPressed: () => Navigator.pop(context, true), child: const Text('Çık')),
        ],
      ),
    );
    return leave ?? false;
  }

  @override
  Widget build(BuildContext context) {
    final session = _session;
    final now = DateTime.now();
    final turn = _feedback == null ? session.currentTurn : null;
    final completed = session.status == InterviewStatus.completed;
    final expired = session.status == InterviewStatus.expired || (turn != null && !session.isActiveAt(now));
    final answeredCount = session.turns.where((t) => t.isAnswered).length;
    final shownTurn = turn?.turnNumber ?? _feedback?.turnNumber ?? answeredCount;

    return PopScope(
      canPop: _answer.text.trim().isEmpty || turn == null,
      onPopInvokedWithResult: (didPop, _) async {
        if (didPop) return;
        final navigator = Navigator.of(context);
        if (await _confirmLeave()) navigator.pop();
      },
      child: PageFrame(
        title: completed ? 'Mülakat raporun' : 'Mülakat simülasyonu',
        eyebrow: completed ? null : 'Soru $shownTurn / ${InterviewSession.totalTurns}',
        showBack: true,
        heroExtra: completed
            ? Row(
                children: [
                  ScoreRing(score: session.overallScore, size: 80, onDark: true, label: 'Genel puan'),
                  const SizedBox(width: 14),
                  Expanded(
                    child: Text(
                      session.sharedWithRecruiter
                          ? 'Rapor İK ile paylaşıldı.'
                          : 'Rapor yalnızca sana görünür.',
                      style: const TextStyle(color: Color(0xEBFFFFFF)),
                    ),
                  ),
                ],
              )
            : _TurnProgress(session: session, now: now),
        children: [
          if (_error != null) MessageBanner(_error!),
          if (_feedback != null)
            _FeedbackCard(
              turn: _feedback!,
              last: session.status != InterviewStatus.inProgress,
              onNext: () => setState(() => _feedback = null),
            ),
          if (completed && _feedback == null) ..._report(session),
          if (!completed && expired && _feedback == null)
            const MessageBanner(
              'Bu oturumun süresi doldu. Cevapladığın sorular aşağıda; başvuru ekranından yeni oturum başlatabilirsin.',
              isError: false,
            ),
          if (turn != null && !expired) _question(turn),
          if (!completed && expired && _feedback == null) ..._answeredTurns(session),
        ],
      ),
    );
  }

  Widget _question(InterviewTurn turn) {
    final textTheme = Theme.of(context).textTheme;
    final length = _answer.text.length;
    return Panel(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Row(
            children: [
              _DifficultyBadge(turn.difficulty),
              if (turn.referencedCvProject != null) ...[
                const SizedBox(width: 8),
                Flexible(
                  child: Text(
                    'CV’ndeki “${turn.referencedCvProject}” projesi',
                    overflow: TextOverflow.ellipsis,
                    style: textTheme.bodySmall?.copyWith(color: AppColors.inkSoft),
                  ),
                ),
              ],
            ],
          ),
          const SizedBox(height: 12),
          Semantics(
            liveRegion: true,
            child: Text(turn.questionText, style: textTheme.titleMedium?.copyWith(height: 1.4)),
          ),
          const SizedBox(height: 16),
          TextField(
            controller: _answer,
            enabled: !_submitting,
            minLines: 6,
            maxLines: 14,
            maxLength: maxAnswerLength,
            keyboardType: TextInputType.multiline,
            decoration: const InputDecoration(labelText: 'Cevabın', alignLabelWithHint: true),
          ),
          const SizedBox(height: 8),
          FilledButton(
            onPressed: _submitting || length == 0 ? null : () => _submit(turn),
            child: Text(_submitting ? 'Cevabın değerlendiriliyor' : 'Cevabı gönder'),
          ),
        ],
      ),
    );
  }

  List<Widget> _report(InterviewSession session) {
    final textTheme = Theme.of(context).textTheme;
    return [
      if (session.summaryFeedback != null)
        Panel(
          title: 'Genel değerlendirme',
          child: Text(session.summaryFeedback!, style: textTheme.bodyLarge),
        ),
      Panel(
        title: 'İK ile paylaş',
        child: SwitchListTile(
          contentPadding: EdgeInsets.zero,
          value: session.sharedWithRecruiter,
          onChanged: _sharing ? null : _share,
          title: const Text('Bu raporu ilanın İK uzmanı görebilsin'),
          subtitle: const Text('İstediğin zaman paylaşımı kaldırabilirsin.'),
        ),
      ),
      ..._answeredTurns(session),
    ];
  }

  List<Widget> _answeredTurns(InterviewSession session) => [
    for (final turn in session.turns.where((t) => t.isAnswered)) AnsweredTurnTile(turn: turn),
  ];
}

/// Tur noktaları, zorluk ve kalan süre.
class _TurnProgress extends StatelessWidget {
  const _TurnProgress({required this.session, required this.now});

  final InterviewSession session;
  final DateTime now;

  @override
  Widget build(BuildContext context) {
    final answered = session.turns.where((turn) => turn.isAnswered).length;
    final expiresAt = session.expiresAt;
    final minutes = expiresAt == null
        ? null
        : (expiresAt.difference(now).inSeconds / 60).ceil().clamp(0, 999);
    return Semantics(
      label: '${InterviewSession.totalTurns} sorudan $answered soru cevaplandı',
      child: Row(
        children: [
          for (var i = 1; i <= InterviewSession.totalTurns; i++)
            Container(
              width: 26,
              height: 6,
              margin: const EdgeInsets.only(right: 5),
              decoration: BoxDecoration(
                borderRadius: BorderRadius.circular(99),
                color: i <= answered ? AppColors.sky : Colors.white.withValues(alpha: 0.22),
              ),
            ),
          const Spacer(),
          if (minutes != null && session.status == InterviewStatus.inProgress)
            Text(
              '$minutes dk kaldı',
              style: const TextStyle(color: Color(0xEBFFFFFF), fontWeight: FontWeight.w600),
            ),
        ],
      ),
    );
  }
}

class _DifficultyBadge extends StatelessWidget {
  const _DifficultyBadge(this.difficulty);

  final Difficulty difficulty;

  @override
  Widget build(BuildContext context) {
    final color = switch (difficulty) {
      Difficulty.easy => AppColors.sky,
      Difficulty.medium => AppColors.brand,
      Difficulty.hard => AppColors.brandDeep,
    };
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
      decoration: BoxDecoration(color: color, borderRadius: BorderRadius.circular(99)),
      child: Text(
        difficulty.label,
        style: const TextStyle(color: Colors.white, fontWeight: FontWeight.w700, fontSize: 12),
      ),
    );
  }
}

/// Cevaptan hemen sonra gösterilen geri bildirim kartı.
class _FeedbackCard extends StatelessWidget {
  const _FeedbackCard({required this.turn, required this.last, required this.onNext});

  final InterviewTurn turn;

  /// Son tur: düğme rapora götürür.
  final bool last;
  final VoidCallback onNext;

  @override
  Widget build(BuildContext context) {
    final textTheme = Theme.of(context).textTheme;
    return Panel(
      child: Semantics(
        liveRegion: true,
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Row(
              children: [
                ScoreRing(score: turn.aiScore, size: 60, label: 'Bu cevabın puanı'),
                const SizedBox(width: 14),
                Expanded(
                  child: Text('${turn.turnNumber}. cevabın değerlendirildi', style: textTheme.titleMedium),
                ),
              ],
            ),
            if (turn.feedback != null) ...[const SizedBox(height: 14), FeedbackBody(turn.feedback!)],
            const SizedBox(height: 14),
            FilledButton(onPressed: onNext, child: Text(last ? 'Raporu gör' : 'Sonraki soru')),
          ],
        ),
      ),
    );
  }
}
