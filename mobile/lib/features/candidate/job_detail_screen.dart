import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

import '../../core/api/api_client.dart';
import '../../core/api/api_exception.dart';
import '../../core/api/candidate_api.dart';
import '../../core/files/pdf_picker.dart';
import '../../core/models/candidate_models.dart';
import '../../ui/data_widgets.dart';
import '../../ui/page_frame.dart';
import '../../ui/theme.dart';
import '../../ui/widgets.dart';
import 'application_detail_screen.dart';
import 'cv_check_screen.dart';

/// İlan detayı ve PDF CV ile başvuru. "Önce CV’mi kontrol et" başvurmadan önce CV kontrolü raporunu açar
/// ([CvCheckScreen]); rapordan aynı dosyayla başvurulursa ekran dönen başvuruyu gösterir.
///
/// Aynı ilana ikinci kez başvurulamaz (geri çekilmiş olsa bile); daha önce başvurulduysa başvuru düğmesi yerine
/// mevcut başvuruya geçiş gösterilir.
class JobDetailScreen extends StatefulWidget {
  const JobDetailScreen({super.key, required this.jobId, this.initialJob});

  final int jobId;

  /// Listeden gelindiyse ilan hemen gösterilir, arka planda tazelenir.
  final Job? initialJob;

  @override
  State<JobDetailScreen> createState() => _JobDetailScreenState();
}

class _JobDetailScreenState extends State<JobDetailScreen> {
  late Future<(Job, Application?)> _future;
  PdfFile? _file;
  bool _applying = false;
  String? _applyError;

  @override
  void initState() {
    super.initState();
    _future = _load();
  }

  Future<(Job, Application?)> _load() async {
    final api = context.read<ApiClient>();
    final results = await Future.wait<Object?>([
      api.job(widget.jobId),
      api.myApplicationForJob(widget.jobId),
    ]);
    return (results[0]! as Job, results[1] as Application?);
  }

  void _reload() => setState(() => _future = _load());

  Future<void> _pick() async {
    final file = await context.read<PdfPicker>()();
    if (file == null || !mounted) return;
    setState(() {
      _file = file;
      _applyError = file.problem;
    });
  }

  /// Seçili dosyayı (yoksa yeni seçileni) CV kontrolüne gönderir. Rapordan başvurulursa ekran, dönen başvuruyla
  /// "Bu ilana başvurdun" hâline geçer.
  Future<void> _check(Job job) async {
    var file = _file;
    if (file == null) {
      file = await context.read<PdfPicker>()();
      if (file == null || !mounted) return;
      setState(() {
        _file = file;
        _applyError = file!.problem;
      });
    }
    if (file.problem != null || !mounted) return;
    final application = await Navigator.of(context).push<Application>(
      MaterialPageRoute(
        builder: (_) => CvCheckScreen(job: job, file: file!),
      ),
    );
    if (application == null || !mounted) return;
    setState(() {
      _file = null;
      _applyError = null;
      _future = Future.value((job, application));
    });
  }

  Future<void> _apply() async {
    final file = _file;
    if (file == null || file.problem != null) return;
    setState(() {
      _applying = true;
      _applyError = null;
    });
    final navigator = Navigator.of(context);
    try {
      final application = await context.read<ApiClient>().apply(widget.jobId, file);
      if (!mounted) return;
      navigator.pushReplacement(
        MaterialPageRoute<void>(
          builder: (_) => ApplicationDetailScreen(applicationId: application.id, justApplied: true),
        ),
      );
    } catch (error) {
      if (!mounted) return;
      final exception = ApiException.from(error);
      setState(() => _applyError = exception.message);
      // Başka cihazdan başvurulmuş olabilir: ekran mevcut başvuruyu göstersin
      if (exception.code == 'DUPLICATE_RESOURCE') _reload();
    } finally {
      if (mounted) setState(() => _applying = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return FutureBuilder<(Job, Application?)>(
      future: _future,
      builder: (context, snapshot) {
        final job = snapshot.data?.$1 ?? widget.initialJob;
        final loading = snapshot.connectionState != ConnectionState.done;
        if (job == null) {
          return PageFrame(
            title: 'İlan',
            showBack: true,
            children: [
              Panel(
                child: snapshot.hasError
                    ? ErrorView(error: snapshot.error!, onRetry: _reload)
                    : const LoadingView(label: 'İlan yükleniyor'),
              ),
            ],
          );
        }
        return PageFrame(
          title: job.title,
          eyebrow: job.companyName,
          subtitle: job.minExperienceYears == 0
              ? 'Deneyim şartı yok'
              : 'En az ${job.minExperienceYears} yıl deneyim',
          showBack: true,
          children: [
            _applySection(job, snapshot, loading),
            Panel(title: 'Aranan yetkinlikler', child: SkillChips(job.requiredSkills)),
            Panel(
              title: 'İlan metni',
              child: Text(
                job.description,
                style: Theme.of(context).textTheme.bodyLarge?.copyWith(height: 1.5),
              ),
            ),
          ],
        );
      },
    );
  }

  Widget _applySection(Job job, AsyncSnapshot<(Job, Application?)> snapshot, bool loading) {
    if (loading) return const Panel(child: LoadingView(label: 'Başvuru durumu yükleniyor'));
    if (snapshot.hasError) {
      return Panel(
        child: ErrorView(error: snapshot.error!, onRetry: _reload),
      );
    }

    final existing = snapshot.data?.$2;
    if (existing != null) {
      return Panel(
        title: 'Bu ilana başvurdun',
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                StatusChip(existing.status),
                const SizedBox(width: 10),
                Text(formatDate(existing.appliedAt), style: const TextStyle(color: AppColors.inkSoft)),
              ],
            ),
            const SizedBox(height: 14),
            FilledButton(
              onPressed: () => Navigator.of(context).push(
                MaterialPageRoute<void>(builder: (_) => ApplicationDetailScreen(applicationId: existing.id)),
              ),
              child: const Text('Başvurunu gör'),
            ),
          ],
        ),
      );
    }
    if (!job.active) {
      return const Panel(child: MessageBanner('Bu ilan başvurulara kapandı.', isError: false));
    }

    final file = _file;
    return Panel(
      title: 'Başvur',
      description:
          'CV’ni PDF olarak seç (en fazla 5 MB). Yapay zekâ CV’ni bu ilana göre okur; sonuç hazır olunca bildirim gelir.',
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          if (file != null)
            Container(
              padding: const EdgeInsets.all(12),
              margin: const EdgeInsets.only(bottom: 12),
              decoration: BoxDecoration(color: AppColors.ice, borderRadius: BorderRadius.circular(12)),
              child: Row(
                children: [
                  const Icon(Icons.picture_as_pdf, color: AppColors.brand),
                  const SizedBox(width: 10),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          file.name,
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: const TextStyle(fontWeight: FontWeight.w700),
                        ),
                        Text(
                          '${(file.bytes.length / 1024).ceil()} KB',
                          style: const TextStyle(color: AppColors.inkSoft, fontSize: 12),
                        ),
                      ],
                    ),
                  ),
                  TextButton(onPressed: _applying ? null : _pick, child: const Text('Değiştir')),
                ],
              ),
            ),
          if (_applyError != null) ...[MessageBanner(_applyError!), const SizedBox(height: 12)],
          if (file == null)
            FilledButton.icon(
              onPressed: _pick,
              icon: const Icon(Icons.upload_file),
              label: const Text('PDF CV seç'),
            )
          else
            FilledButton(
              onPressed: _applying || file.problem != null ? null : _apply,
              child: Text(_applying ? 'Gönderiliyor' : 'Başvur'),
            ),
          const SizedBox(height: 10),
          OutlinedButton.icon(
            onPressed: _applying || (file != null && file.problem != null) ? null : () => _check(job),
            icon: const Icon(Icons.fact_check_outlined),
            label: const Text('Önce CV’mi kontrol et'),
          ),
        ],
      ),
    );
  }
}
