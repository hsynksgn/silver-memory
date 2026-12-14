import 'package:flutter/material.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:provider/provider.dart';

import 'core/api/api_client.dart';
import 'core/files/file_saver.dart';
import 'core/files/pdf_picker.dart';
import 'core/models/user.dart';
import 'core/session/key_value_store.dart';
import 'core/session/roadmap_progress_store.dart';
import 'core/session/session_controller.dart';
import 'core/sse/live_updates.dart';
import 'features/auth/login_screen.dart';
import 'features/candidate/candidate_home.dart';
import 'features/recruiter/recruiter_home.dart';
import 'ui/theme.dart';

/// Uygulamanın bağımlılıkları: `main` gerçeklerini, testler sahtelerini verir.
class AppDependencies {
  const AppDependencies({
    required this.session,
    required this.api,
    required this.live,
    required this.store,
    this.pickPdf = pickPdfWithFilePicker,
    this.saveFile = savePdfWithFilePicker,
  });

  final SessionController session;
  final ApiClient api;
  final LiveUpdates live;

  /// Cihazda saklanan küçük veriler (ör. yol haritasında tamamlanan haftalar).
  final KeyValueStore store;

  /// PDF seçici (testlerde sahte).
  final PdfPicker pickPdf;

  /// Dosya kaydedici (İK'nın indirdiği CV; testlerde sahte).
  final FileSaver saveFile;
}

/// Kök bileşen: bağımlılıkları sağlar ve oturum durumuna göre giriş ya da rol ekranını gösterir.
class AiHireApp extends StatelessWidget {
  const AiHireApp({super.key, required this.dependencies});

  final AppDependencies dependencies;

  @override
  Widget build(BuildContext context) {
    return MultiProvider(
      providers: [
        ChangeNotifierProvider<SessionController>.value(value: dependencies.session),
        Provider<ApiClient>.value(value: dependencies.api),
        ChangeNotifierProvider<LiveUpdates>.value(value: dependencies.live),
        Provider<PdfPicker>.value(value: dependencies.pickPdf),
        Provider<FileSaver>.value(value: dependencies.saveFile),
        Provider<RoadmapProgressStore>.value(value: RoadmapProgressStore(dependencies.store)),
      ],
      child: MaterialApp(
        title: 'AI-Hire',
        debugShowCheckedModeBanner: false,
        theme: buildTheme(),
        // Türkçe: tarih seçici, metin seçim menüsü ("Yapıştır") gibi hazır bileşenler Türkçe görünür
        locale: const Locale('tr'),
        supportedLocales: const [Locale('tr')],
        localizationsDelegates: GlobalMaterialLocalizations.delegates,
        home: const AuthGate(),
      ),
    );
  }
}

/// Oturum durumuna göre kök ekranı seçer.
///
/// Durum değişince (giriş, çıkış, 401) üstte açık kalmış sayfalar kapatılır: kayıt sayfası girişten sonra,
/// derindeki bir ekran oturum düşünce ekranda asılı kalmaz.
class AuthGate extends StatefulWidget {
  const AuthGate({super.key});

  @override
  State<AuthGate> createState() => _AuthGateState();
}

class _AuthGateState extends State<AuthGate> {
  AuthStatus? _lastStatus;

  @override
  Widget build(BuildContext context) {
    final session = context.watch<SessionController>();
    if (_lastStatus != null && _lastStatus != session.status) {
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (mounted) Navigator.of(context).popUntil((route) => route.isFirst);
      });
    }
    _lastStatus = session.status;

    return switch (session.status) {
      AuthStatus.loading => const Scaffold(body: Center(child: CircularProgressIndicator())),
      AuthStatus.signedOut => const LoginScreen(),
      AuthStatus.signedIn =>
        session.user?.role == UserRole.recruiter
            ? const RecruiterHome(key: ValueKey('recruiter-home'))
            : const CandidateHome(key: ValueKey('candidate-home')),
    };
  }
}
