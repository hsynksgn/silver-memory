import 'dart:async';

import 'package:flutter/foundation.dart';

import '../api/api_client.dart';
import '../api/api_exception.dart';
import '../session/session_controller.dart';
import 'sse_client.dart';
import 'sse_event.dart';
import 'sse_transport.dart';

/// Oturum açıkken canlı bildirim akışını açık tutar; çıkışta kapatır.
///
/// Ekranlar [events] akışını dinleyip ilgili veriyi yeniler (ör. analiz bitince başvuru listesi);
/// [status] üst çubuktaki "Canlı" göstergesini besler.
class LiveUpdates extends ChangeNotifier {
  LiveUpdates({
    required SessionController session,
    required ApiClient api,
    required SseTransport transport,
    required String apiRoot,
    SseClient? client,
  }) : _session = session,
       _client =
           client ??
           SseClient(
             getTicket: () async {
               try {
                 return await api.sseTicket();
               } on ApiException catch (error) {
                 if (error.status == 401) throw const SseAuthException();
                 rethrow;
               }
             },
             transport: transport,
             urlForTicket: (ticket) => '$apiRoot/sse/subscribe?ticket=${Uri.encodeQueryComponent(ticket)}',
           ) {
    // API istemcisinin 401 dinleyicisi zaten çıkış yapar; bu, onun devreye girmediği durumlar için güvencedir
    _client.onAuthError = () => _session.signOut(SignOutReason.expired);
    _client.status.addListener(notifyListeners);
    _session.addListener(_syncWithSession);
    _syncWithSession();
  }

  final SessionController _session;
  final SseClient _client;

  SseStatus get status => _client.status.value;

  Stream<SseEvent> get events => _client.events;

  void _syncWithSession() {
    if (_session.status == AuthStatus.signedIn) {
      _client.start();
    } else {
      unawaited(_client.stop());
    }
  }

  @override
  void dispose() {
    _session.removeListener(_syncWithSession);
    _client.status.removeListener(notifyListeners);
    unawaited(_client.dispose());
    super.dispose();
  }
}
