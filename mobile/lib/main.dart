import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import 'app.dart';
import 'core/api/api_client.dart';
import 'core/config.dart';
import 'core/session/key_value_store.dart';
import 'core/session/session.dart';
import 'core/session/session_controller.dart';
import 'core/sse/live_updates.dart';
import 'core/sse/sse_transport_platform.dart';

/// Uygulamanın giriş noktası: gerçek bağımlılıkları kurar.
///
/// Backend adresi derlemede verilir: `flutter run --dart-define=API_BASE_URL=http://10.0.2.2:8080`
void main() {
  WidgetsFlutterBinding.ensureInitialized();
  LicenseRegistry.addLicense(_fontLicenses);

  final store = SecureKeyValueStore();
  final session = SessionController(SessionStore(store));
  final api = ApiClient(baseUrl: AppConfig.apiRoot, tokenProvider: () => session.token);
  // Sunucu oturumu geçersiz saydı (süre doldu, hesap silindi): kullanıcı giriş ekranına döner
  api.onUnauthorized = () => session.signOut(SignOutReason.expired);
  final live = LiveUpdates(
    session: session,
    api: api,
    transport: createPlatformSseTransport(api.dio),
    apiRoot: AppConfig.apiRoot,
  );
  unawaited(session.restore());

  runApp(
    AiHireApp(
      dependencies: AppDependencies(session: session, api: api, live: live, store: store),
    ),
  );
}

/// Gömülü yazı tiplerinin SIL Open Font License metinleri; lisans ekranında (`showLicensePage`) görünür.
/// OFL, fontla birlikte dağıtılan yazılımın lisansı göstermesini ister.
Stream<LicenseEntry> _fontLicenses() async* {
  for (final (family, file) in [
    ('Bricolage Grotesque', 'OFL-BricolageGrotesque.txt'),
    ('Public Sans', 'OFL-PublicSans.txt'),
  ]) {
    yield LicenseEntryWithLineBreaks([family], await rootBundle.loadString('assets/fonts/$file'));
  }
}
