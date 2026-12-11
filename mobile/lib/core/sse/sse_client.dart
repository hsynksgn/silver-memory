import 'dart:async';
import 'dart:convert';
import 'dart:math';

import 'package:flutter/foundation.dart';

import 'sse_event.dart';
import 'sse_parser.dart';
import 'sse_transport.dart';

/// Bağlantının ekranda gösterilen durumu.
enum SseStatus { connecting, open, reconnecting, closed }

/// Bilet alınamadı çünkü oturum geçersiz (401): yeniden denemek anlamsız, döngü durur.
class SseAuthException implements Exception {
  const SseAuthException();
}

/// Yeniden bağlanma beklemesi: art arda başarısızlıkta 1, 2, 4 ... saniye, en fazla 30 saniye.
Duration sseBackoffDelay(int attempt) => Duration(milliseconds: min(1000 * pow(2, attempt).toInt(), 30000));

/// Canlı bildirim akışı (spesifikasyon Bölüm 6.7 ve 9): önce JWT ile tek kullanımlık bilet alınır, sonra
/// `/api/sse/subscribe?ticket=...` akışı açılır. Koparsa YENİ biletle yeniden bağlanılır (eski bilet
/// kullanılmıştır, sunucu 401 döner).
///
/// Web istemcisindeki kurallarla aynıdır:
/// - [idleTimeout] boyunca hiç bayt gelmezse bağlantı ölü sayılır (backend 25 sn'de bir kalp atışı gönderir).
///   Telefon ağ değiştirince veya uykudan uyanınca TCP bağlantısı çoğu zaman hata vermeden asılı kalır.
/// - Bağlantı [stableAfter]'dan kısa sürdüyse bekleme süresi sıfırlanmaz; sunucu hemen kapatıyorsa
///   saniyede bir yeniden bağlanma döngüsü oluşmaz.
class SseClient {
  SseClient({
    required this.getTicket,
    required this.transport,
    required this.urlForTicket,
    this.idleTimeout = const Duration(seconds: 60),
    this.stableAfter = const Duration(seconds: 10),
    Future<void> Function(Duration delay)? sleep,
    DateTime Function()? now,
  }) : _sleep = sleep ?? Future<void>.delayed,
       _now = now ?? DateTime.now;

  /// Her denemede yeni bilet alır; oturum geçersizse [SseAuthException] fırlatır.
  final Future<String> Function() getTicket;
  final SseTransport transport;
  final String Function(String ticket) urlForTicket;
  final Duration idleTimeout;
  final Duration stableAfter;
  final Future<void> Function(Duration delay) _sleep;
  final DateTime Function() _now;

  /// Oturum geçersizleştiğinde çağrılır (uygulama çıkış yapar).
  void Function()? onAuthError;

  final _events = StreamController<SseEvent>.broadcast();
  final ValueNotifier<SseStatus> status = ValueNotifier(SseStatus.closed);

  Stream<SseEvent> get events => _events.stream;

  bool _running = false;
  SseCancel? _attempt;
  Completer<void>? _stopSignal;
  Future<void>? _loop;

  bool get isRunning => _running;

  /// Döngüyü başlatır; zaten çalışıyorsa bir şey yapmaz.
  void start() {
    if (_running) return;
    _running = true;
    _stopSignal = Completer<void>();
    _loop = _run();
  }

  /// Döngüyü durdurur ve bitmesini bekler (çıkışta / uygulama kapanırken).
  Future<void> stop() async {
    if (!_running) return;
    _running = false;
    if (!(_stopSignal?.isCompleted ?? true)) _stopSignal!.complete();
    _attempt?.cancel();
    await _loop;
  }

  /// Kaynakları bırakır.
  Future<void> dispose() async {
    await stop();
    await _events.close();
    status.dispose();
  }

  void _report(SseStatus value) {
    if (_running) status.value = value;
  }

  Future<void> _run() async {
    var attempt = 0;
    while (_running) {
      _report(attempt == 0 ? SseStatus.connecting : SseStatus.reconnecting);
      final cancel = SseCancel();
      _attempt = cancel;
      Timer? idleTimer;
      void resetIdle() {
        idleTimer?.cancel();
        idleTimer = Timer(idleTimeout, cancel.cancel);
      }

      DateTime? openedAt;
      try {
        final ticket = await getTicket();
        if (!_running) break;
        final response = await transport.open(urlForTicket(ticket), cancel);
        if (response.statusCode != 200 || !response.contentType.contains('text/event-stream')) {
          throw StateError('SSE açılamadı: ${response.statusCode}');
        }
        openedAt = _now();
        resetIdle();
        _report(SseStatus.open);
        await _consume(response.body, cancel, resetIdle);
        // Normal bitiş: sunucu kapattı veya sessizlik zamanlayıcısı kopardı; yeniden bağlanılır
      } on SseAuthException {
        onAuthError?.call();
        break;
      } catch (_) {
        // Ağ hatası, 5xx, kullanılmış bilet: aşağıda beklenip yeni biletle denenir
      } finally {
        idleTimer?.cancel();
        _attempt = null;
      }
      if (!_running) break;
      if (openedAt != null && _now().difference(openedAt) >= stableAfter) attempt = 0;
      _report(SseStatus.reconnecting);
      // Bekleme çıkışta yarıda kesilir
      await Future.any([_sleep(sseBackoffDelay(attempt)), _stopSignal!.future]);
      attempt++;
    }
    _running = false;
    status.value = SseStatus.closed;
  }

  /// Gövdeyi okur; iptal gelince aboneliği bırakıp hemen döner.
  Future<void> _consume(Stream<List<int>> body, SseCancel cancel, void Function() onActivity) {
    final done = Completer<void>();
    final parser = SseParser();
    late final StreamSubscription<List<int>> subscription;
    subscription = body.listen(
      (chunk) {
        onActivity();
        for (final message in parser.add(chunk)) {
          _dispatch(message);
        }
      },
      onError: (Object error) {
        if (!done.isCompleted) done.completeError(error);
      },
      onDone: () {
        if (!done.isCompleted) done.complete();
      },
      cancelOnError: true,
    );
    cancel.onCancel(() {
      subscription.cancel();
      if (!done.isCompleted) done.complete();
    });
    return done.future;
  }

  void _dispatch(SseMessage message) {
    final type = SseEventType.fromWire(message.event);
    if (type == null || message.data.isEmpty) return;
    try {
      final payload = jsonDecode(message.data);
      if (payload is Map<String, dynamic>) _events.add(SseEvent(type, payload));
    } catch (_) {
      // Bozuk bir olay bağlantıyı düşürmemeli; ekranlar veriyi zaten REST'ten tazeler
    }
  }
}
