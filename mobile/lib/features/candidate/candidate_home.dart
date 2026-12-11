import 'dart:async';

import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

import '../../core/sse/live_updates.dart';
import '../../core/sse/sse_event.dart';
import 'application_detail_screen.dart';
import 'applications_tab.dart';
import 'jobs_tab.dart';
import 'profile_tab.dart';
import 'recommendations_tab.dart';

/// Aday ana ekranı: alt gezinme çubuğu ve dört sekme (öneriler, ilanlar, başvurular, profil).
///
/// Sekmeler [IndexedStack] içinde durur: sekme değiştirince arama ve kaydırma konumu kaybolmaz. Analiz bitince
/// gelen canlı bildirim, aday hangi ekranda olursa olsun kısa bir mesajla duyurulur.
class CandidateHome extends StatefulWidget {
  const CandidateHome({super.key});

  @override
  State<CandidateHome> createState() => _CandidateHomeState();
}

class _CandidateHomeState extends State<CandidateHome> {
  static const profileTab = 3;

  int _index = 0;
  StreamSubscription<SseEvent>? _events;

  @override
  void initState() {
    super.initState();
    _events = context.read<LiveUpdates>().events.listen(_announce);
  }

  @override
  void dispose() {
    _events?.cancel();
    super.dispose();
  }

  void _announce(SseEvent event) {
    final applicationId = event.applicationId;
    if (!mounted || !event.isApplicationEvent || applicationId == null) return;
    final title = event.jobTitle ?? 'Başvurun';
    final text = event.type == SseEventType.applicationAnalyzed
        ? '“$title” başvurunun analizi hazır${event.aiMatchScore == null ? '' : ': ${event.aiMatchScore} puan'}.'
        : '“$title” başvurun analiz edilemedi.';
    final messenger = ScaffoldMessenger.of(context);
    messenger.hideCurrentSnackBar();
    messenger.showSnackBar(
      SnackBar(
        content: Text(text),
        duration: const Duration(seconds: 6),
        // Eylem düğmeli mesaj varsayılan olarak ekranda kalır; bildirim kısa süre sonra kendiliğinden kapansın
        persist: false,
        action: SnackBarAction(
          label: 'Aç',
          onPressed: () => Navigator.of(context).push(
            MaterialPageRoute<void>(builder: (_) => ApplicationDetailScreen(applicationId: applicationId)),
          ),
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      body: IndexedStack(
        index: _index,
        children: [
          RecommendationsTab(onOpenProfile: () => setState(() => _index = profileTab)),
          const JobsTab(),
          const ApplicationsTab(),
          const ProfileTab(),
        ],
      ),
      bottomNavigationBar: NavigationBar(
        selectedIndex: _index,
        onDestinationSelected: (index) => setState(() => _index = index),
        destinations: const [
          NavigationDestination(
            icon: Icon(Icons.auto_awesome_outlined),
            selectedIcon: Icon(Icons.auto_awesome),
            label: 'Öneriler',
          ),
          NavigationDestination(
            icon: Icon(Icons.work_outline),
            selectedIcon: Icon(Icons.work),
            label: 'İlanlar',
          ),
          NavigationDestination(
            icon: Icon(Icons.assignment_outlined),
            selectedIcon: Icon(Icons.assignment),
            label: 'Başvurularım',
          ),
          NavigationDestination(
            icon: Icon(Icons.person_outline),
            selectedIcon: Icon(Icons.person),
            label: 'Profil',
          ),
        ],
      ),
    );
  }
}
