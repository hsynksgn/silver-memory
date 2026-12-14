import 'dart:async';
import 'dart:convert';
import 'dart:typed_data';

import 'package:ai_hire_mobile/app.dart';
import 'package:ai_hire_mobile/core/api/api_client.dart';
import 'package:ai_hire_mobile/core/api/candidate_api.dart';
import 'package:ai_hire_mobile/core/models/user.dart';
import 'package:ai_hire_mobile/core/session/key_value_store.dart';
import 'package:ai_hire_mobile/core/session/session.dart';
import 'package:ai_hire_mobile/core/session/session_controller.dart';
import 'package:ai_hire_mobile/core/sse/live_updates.dart';
import 'package:ai_hire_mobile/core/sse/sse_client.dart';
import 'package:ai_hire_mobile/core/sse/sse_transport.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

/// Sahte HTTP yanıtı.
class FakeReply {
  const FakeReply(this.status, [this.body, this.headers = const {}]);

  final int status;
  final Object? body;

  /// Ek yanıt başlıkları (ör. `content-disposition`).
  final Map<String, String> headers;
}

/// Ağa çıkmadan istekleri yanıtlayan dio adaptörü. Gerçek [ApiClient] (interceptor'ları dahil) test edilir.
class FakeAdapter implements HttpClientAdapter {
  FakeAdapter(this.handler);

  /// İstek → yanıt. null dönerse bağlantı hatası (sunucuya ulaşılamadı) üretilir.
  FakeReply? Function(RequestOptions options) handler;
  final List<RequestOptions> requests = [];

  @override
  Future<ResponseBody> fetch(
    RequestOptions options,
    Stream<Uint8List>? requestStream,
    Future<void>? cancelFuture,
  ) async {
    requests.add(options);
    final reply = handler(options);
    if (reply == null) {
      throw DioException.connectionError(requestOptions: options, reason: 'test: sunucu yok');
    }
    final body = reply.body;
    final isJson = body is Map || body is List;
    return ResponseBody.fromString(
      body == null ? '' : (isJson ? jsonEncode(body) : '$body'),
      reply.status,
      headers: {
        Headers.contentTypeHeader: [isJson ? 'application/json' : 'text/html'],
        for (final MapEntry(:key, :value) in reply.headers.entries) key: [value],
      },
    );
  }

  @override
  void close({bool force = false}) {}
}

/// Backend'in standart hata gövdesi.
Map<String, dynamic> errorBody(
  int status,
  String code,
  String message, [
  List<Map<String, String>> fields = const [],
]) => {
  'timestamp': '2026-12-10T10:00:00Z',
  'status': status,
  'error': 'ERR',
  'code': code,
  'message': message,
  'path': '/api/test',
  'fieldErrors': fields,
};

/// Kullanıcı JSON'u.
Map<String, dynamic> userJson({int id = 1, String fullName = 'Ayşe Kara', String role = 'CANDIDATE'}) => {
  'id': id,
  'fullName': fullName,
  'email': 'ayse@example.com',
  'role': role,
  'title': null,
  'hasProfileCv': false,
  'talentPoolConsent': false,
  'createdAt': '2026-12-10T10:00:00Z',
};

/// Giriş/kayıt yanıtı (token yarın sona erer).
Map<String, dynamic> authJson({String role = 'CANDIDATE', String fullName = 'Ayşe Kara'}) => {
  'token': 'test-token',
  'tokenType': 'Bearer',
  'expiresAt': DateTime.now().toUtc().add(const Duration(days: 1)).toIso8601String(),
  'user': userJson(role: role, fullName: fullName),
};

/// Hiç veri getirmeyen, yalnızca iptal edilince biten SSE taşıyıcısı: widget testlerinde canlı akış
/// arka planda zamanlayıcı bırakmaz.
class IdleSseTransport implements SseTransport {
  @override
  Future<SseResponse> open(String url, SseCancel cancel) {
    final completer = Completer<SseResponse>();
    cancel.onCancel(() {
      if (!completer.isCompleted) completer.completeError(StateError('iptal'));
    });
    return completer.future;
  }
}

/// Açık kalan SSE akışı: test [send] ile olay gönderir (ör. "analiz bitti"). İptal edilince akış kapanır.
class OpenSseTransport implements SseTransport {
  StreamController<List<int>>? _current;

  @override
  Future<SseResponse> open(String url, SseCancel cancel) async {
    final controller = StreamController<List<int>>();
    cancel.onCancel(() => controller.close());
    _current = controller;
    return SseResponse(statusCode: 200, contentType: 'text/event-stream', body: controller.stream);
  }

  /// Açık akışa bir olay yazar.
  void send(String event, Map<String, dynamic> payload) {
    final controller = _current;
    if (controller == null || controller.isClosed) throw StateError('SSE akışı açık değil');
    controller.add(utf8.encode('event: $event\ndata: ${jsonEncode(payload)}\n\n'));
  }
}

/// Test uygulaması: bellek içi depo, sahte adaptörlü gerçek API istemcisi.
class TestApp {
  TestApp({FakeReply? Function(RequestOptions options)? handler})
    : adapter = FakeAdapter(handler ?? (_) => const FakeReply(404)),
      store = MemoryKeyValueStore() {
    session = SessionController(SessionStore(store));
    api = ApiClient(
      baseUrl: 'http://test/api',
      tokenProvider: () => session.token,
      dio: Dio(BaseOptions(baseUrl: 'http://test/api')),
    );
    api.dio.httpClientAdapter = adapter;
    api.onUnauthorized = () => session.signOut(SignOutReason.expired);
    // Canlı akış ağsız bir istemciyle kurulur: bilet hemen gelir, akış açık kalır ve test [sse] ile olay
    // gönderir. Bağlantı döngüsü sahte sunucuya istek atıp yeniden deneme zamanlayıcıları bırakmaz.
    live = LiveUpdates(
      session: session,
      api: api,
      transport: IdleSseTransport(),
      apiRoot: 'http://test/api',
      client: SseClient(getTicket: () async => 'test-ticket', transport: sse, urlForTicket: (t) => t),
    );
  }

  final FakeAdapter adapter;
  final OpenSseTransport sse = OpenSseTransport();
  final MemoryKeyValueStore store;
  late final SessionController session;
  late final ApiClient api;
  late final LiveUpdates live;

  /// PDF seçicinin bir sonraki seçimde döndüreceği dosya (null: kullanıcı vazgeçti).
  PdfFile? nextPdf;

  /// Kaydedilen dosyalar (ad → baytlar). [cancelSave] true ise kullanıcı kaydetme penceresinden vazgeçer.
  final Map<String, List<int>> savedFiles = {};
  bool cancelSave = false;

  /// Uygulamayı açar (saklı oturum yoksa giriş ekranı).
  Future<void> pump(WidgetTester tester) async {
    await session.restore();
    await tester.pumpWidget(
      AiHireApp(
        dependencies: AppDependencies(
          session: session,
          api: api,
          live: live,
          store: store,
          pickPdf: () async => nextPdf,
          saveFile: ({required fileName, required bytes}) async {
            if (cancelSave) return false;
            savedFiles[fileName] = bytes;
            return true;
          },
        ),
      ),
    );
    await tester.pumpAndSettle();
  }

  /// Ağa çıkmadan oturum açar (ekranın kendisini değil, oturum açık hâlini test eden senaryolar için).
  Future<void> signInDirectly(WidgetTester tester, {String role = 'CANDIDATE'}) async {
    await session.signIn(AuthResponse.fromJson(authJson(role: role)));
    await tester.pumpAndSettle();
  }

  /// Zamanlayıcıları (oturum süresi, SSE) kapatır; test bitmeden çağrılmalıdır.
  Future<void> dispose(WidgetTester tester) async {
    await tester.pumpWidget(const SizedBox());
    await session.signOut();
    live.dispose();
    session.dispose();
  }
}
