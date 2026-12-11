import 'dart:async';
import 'dart:convert';

import 'package:ai_hire_mobile/core/sse/sse_client.dart';
import 'package:ai_hire_mobile/core/sse/sse_event.dart';
import 'package:ai_hire_mobile/core/sse/sse_transport.dart';
import 'package:flutter_test/flutter_test.dart';

/// Her açılışta yeni bir akış veren sahte taşıyıcı; test akışa elle veri yazar ve kapatır.
class ScriptedTransport implements SseTransport {
  final List<String> urls = [];
  final List<StreamController<List<int>>> streams = [];
  int statusCode = 200;
  final _opened = StreamController<int>.broadcast();

  /// Bir sonraki açılışı bekler (açılış sırası).
  Future<int> nextOpen() => _opened.stream.first;

  @override
  Future<SseResponse> open(String url, SseCancel cancel) async {
    urls.add(url);
    final controller = StreamController<List<int>>();
    cancel.onCancel(() => controller.close());
    streams.add(controller);
    _opened.add(streams.length);
    return SseResponse(
      statusCode: statusCode,
      contentType: 'text/event-stream;charset=UTF-8',
      body: controller.stream,
    );
  }

  void send(int index, String text) => streams[index].add(utf8.encode(text));
}

void main() {
  late ScriptedTransport transport;
  late int ticketCount;
  late SseClient client;

  SseClient build({
    Future<String> Function()? getTicket,
    Duration idleTimeout = const Duration(seconds: 60),
  }) {
    ticketCount = 0;
    return SseClient(
      getTicket:
          getTicket ??
          () async {
            ticketCount++;
            return 'ticket-$ticketCount';
          },
      transport: transport,
      urlForTicket: (ticket) => 'http://test/api/sse/subscribe?ticket=$ticket',
      idleTimeout: idleTimeout,
      // Yeniden bağlanma beklemesi testte atlanır
      sleep: (_) async {},
    );
  }

  setUp(() => transport = ScriptedTransport());
  tearDown(() => client.dispose());

  test('bilet alıp bağlanır, durumu "open" yapar ve olayları iletir', () async {
    client = build();
    final event = client.events.first;
    client.start();
    await transport.nextOpen();
    await Future<void>.delayed(Duration.zero);

    expect(transport.urls.single, endsWith('ticket=ticket-1'));
    expect(client.status.value, SseStatus.open);

    transport.send(0, 'event: APPLICATION_ANALYZED\ndata: {"applicationId":7,"aiMatchScore":82}\n\n');
    final received = await event;
    expect(received.type, SseEventType.applicationAnalyzed);
    expect(received.applicationId, 7);
    expect(received.aiMatchScore, 82);
  });

  test('bilinmeyen ve bozuk olayları atlar, bağlantıyı düşürmez', () async {
    client = build();
    final events = <SseEvent>[];
    client.events.listen(events.add);
    client.start();
    await transport.nextOpen();

    transport.send(0, 'event: YENI_OLAY\ndata: {}\n\nevent: APPLICATION_FAILED\ndata: {bozuk\n\n');
    transport.send(0, 'event: BATCH_COMPLETED\ndata: {"batchId":1}\n\n');
    await Future<void>.delayed(Duration.zero);

    expect(events.map((event) => event.type), [SseEventType.batchCompleted]);
    expect(transport.streams, hasLength(1));
  });

  test('sunucu bağlantıyı kapatınca YENİ biletle yeniden bağlanır', () async {
    client = build();
    client.start();
    await transport.nextOpen();
    final reopened = transport.nextOpen();

    await transport.streams[0].close();
    await reopened;

    expect(transport.urls, [endsWith('ticket=ticket-1'), endsWith('ticket=ticket-2')]);
  });

  test('akış başarısız durum koduyla açılırsa yeniden dener', () async {
    transport.statusCode = 503;
    client = build();
    client.start();
    await transport.nextOpen();
    transport.statusCode = 200;
    await transport.nextOpen();

    expect(transport.urls, hasLength(2));
  });

  test('sessiz kalan bağlantıyı koparıp yeniden kurar (asılı kalan TCP)', () async {
    client = build(idleTimeout: const Duration(milliseconds: 30));
    client.start();
    await transport.nextOpen();
    // Hiç veri gönderilmez: zaman aşımı denemeyi iptal eder
    await transport.nextOpen().timeout(const Duration(seconds: 2));

    expect(transport.urls, hasLength(2));
  });

  test('bilet 401 ile reddedilirse döngüyü durdurur ve oturum hatası bildirir', () async {
    var authErrors = 0;
    client = build(getTicket: () async => throw const SseAuthException());
    client.onAuthError = () => authErrors++;
    client.start();
    await Future<void>.delayed(const Duration(milliseconds: 10));

    expect(authErrors, 1);
    expect(client.isRunning, isFalse);
    expect(client.status.value, SseStatus.closed);
    expect(transport.urls, isEmpty);
  });

  test('stop bağlantıyı kapatır ve durumu "closed" yapar', () async {
    client = build();
    client.start();
    await transport.nextOpen();

    await client.stop();

    expect(client.status.value, SseStatus.closed);
    expect(transport.streams.single.isClosed, isTrue);
  });

  test('bekleme süresi art arda başarısızlıkta artar, 30 saniyede durur', () {
    client = build();
    expect(sseBackoffDelay(0), const Duration(seconds: 1));
    expect(sseBackoffDelay(3), const Duration(seconds: 8));
    expect(sseBackoffDelay(10), const Duration(seconds: 30));
  });
}
