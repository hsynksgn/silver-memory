import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

import '../../core/api/api_client.dart';
import '../../core/api/api_exception.dart';
import '../../core/api/candidate_api.dart';
import '../../core/models/candidate_models.dart';
import '../../core/session/session_controller.dart';
import '../../ui/data_widgets.dart';
import '../../ui/page_frame.dart';
import '../../ui/widgets.dart';
import 'job_card.dart';

/// "Sana özel ilanlar": profil CV'sine anlamca en yakın açık ilanlar (backend pgvector benzerliği).
/// Profil CV'si yoksa öneri hesaplanamaz; ekran CV yüklemeye yönlendirir.
class RecommendationsTab extends StatefulWidget {
  const RecommendationsTab({super.key, required this.onOpenProfile});

  /// Profil sekmesine geçer (CV yükleme orada).
  final VoidCallback onOpenProfile;

  @override
  State<RecommendationsTab> createState() => _RecommendationsTabState();
}

class _RecommendationsTabState extends State<RecommendationsTab> {
  Future<List<RecommendedJob>>? _future;
  bool? _hadCv;

  Future<void> _load() {
    final future = context.read<ApiClient>().recommendedJobs();
    setState(() {
      _future = future;
    });
    return future.then((_) {}, onError: (_) {});
  }

  @override
  Widget build(BuildContext context) {
    final hasCv = context.select<SessionController, bool>((session) => session.user?.hasProfileCv ?? false);
    // CV yeni yüklendiyse (veya ilk açılışta) öneriler bir kez yüklenir
    if (hasCv && _hadCv != true) {
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (mounted) _load();
      });
    }
    _hadCv = hasCv;

    return PageFrame(
      title: 'Sana özel ilanlar',
      subtitle: 'Profil CV’ne anlamca en yakın açık ilanlar.',
      onRefresh: hasCv ? _load : null,
      children: [
        if (!hasCv)
          _NoCvPanel(onOpenProfile: widget.onOpenProfile)
        else
          FutureBuilder<List<RecommendedJob>>(
            future: _future,
            builder: (context, snapshot) {
              if (snapshot.connectionState != ConnectionState.done) {
                return const Panel(child: LoadingView(label: 'Öneriler yükleniyor'));
              }
              final error = snapshot.error;
              if (error != null) {
                // Profil CV'si backend'de yoksa (ör. başka cihazdan silindi) 422 döner
                if (ApiException.from(error).code == 'UNPROCESSABLE') {
                  return _NoCvPanel(onOpenProfile: widget.onOpenProfile);
                }
                return Panel(
                  child: ErrorView(error: error, onRetry: _load),
                );
              }
              final jobs = snapshot.data ?? const <RecommendedJob>[];
              if (jobs.isEmpty) {
                return const Panel(
                  child: EmptyView(
                    icon: Icons.travel_explore,
                    title: 'Şu an sana uygun açık ilan yok',
                    message:
                        'Yeni ilanlar açıldıkça burada görünür. Bu arada İlanlar sekmesinden arama yapabilirsin.',
                  ),
                );
              }
              return Column(
                children: [
                  for (final item in jobs)
                    Padding(
                      padding: const EdgeInsets.only(bottom: 10),
                      child: JobCard(job: item.job, badge: SimilarityBadge(item.percent)),
                    ),
                ],
              );
            },
          ),
      ],
    );
  }
}

class _NoCvPanel extends StatelessWidget {
  const _NoCvPanel({required this.onOpenProfile});

  final VoidCallback onOpenProfile;

  @override
  Widget build(BuildContext context) {
    return Panel(
      child: EmptyView(
        icon: Icons.description_outlined,
        title: 'Önce profil CV’ni yükle',
        message: 'Öneriler CV’ndeki yetkinliklere göre hesaplanır. CV’ni bir kez yüklemen yeterli.',
        action: FilledButton.icon(
          onPressed: onOpenProfile,
          icon: const Icon(Icons.upload_file),
          label: const Text('Profil CV’ni yükle'),
        ),
      ),
    );
  }
}
