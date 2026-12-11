import 'package:ai_hire_mobile/core/sse/sse_event.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../support/candidate_fixtures.dart';
import '../support/fakes.dart';

/// İK ekranları (6c): ilanlar, istatistikler, yüksek puanlı adaylar, karar ve ilan kapatma.
void main() {
  late Routes routes;
  late TestApp app;

  setUp(() {
    routes = Routes()
      ..on(
        'GET /jobs/mine',
        FakeReply(
          200,
          pageJson([
            recruiterJobJson(),
            recruiterJobJson(id: 2, active: false, count: 0, title: 'React Geliştirici'),
          ]),
        ),
      )
      ..on('GET /jobs/1', FakeReply(200, jobJson()))
      ..on('GET /jobs/1/stats', FakeReply(200, statsJson()))
      ..on(
        'GET /applications',
        FakeReply(
          200,
          pageJson([
            {
              ...applicationJson(id: 10, score: 91),
              'candidateFullName': 'Ayşe Kara',
              'suspiciousScore': true,
            },
            {...applicationJson(id: 11, score: 64, status: 'SHORTLISTED'), 'candidateFullName': 'Mert Demir'},
          ]),
        ),
      );
    app = TestApp(handler: routes.handle);
  });

  Future<void> open(WidgetTester tester) async {
    await app.pump(tester);
    await app.signInDirectly(tester, role: 'RECRUITER');
  }

  Future<void> tap(WidgetTester tester, Finder finder) async {
    await tester.ensureVisible(finder);
    await tester.pumpAndSettle();
    await tester.tap(finder);
    await tester.pumpAndSettle();
  }

  /// Ekran okuyucu etiketi verilmiş bileşen (ScoreRing ve dağılım çubukları etiketi Semantics ile verir).
  Finder semanticsLabel(String label) =>
      find.byWidgetPredicate((widget) => widget is Semantics && widget.properties.label == label);

  List<RequestOptions> requests(String method, String path) =>
      app.adapter.requests.where((r) => r.method == method && r.path == path).toList();

  testWidgets('ilanlar yayın durumu ve başvuru sayısıyla listelenir', (tester) async {
    await open(tester);

    expect(find.text('İlanların'), findsOneWidget);
    expect(find.text('1 yayında, 1 kapalı ilan'), findsOneWidget);
    expect(find.text('Java Geliştirici'), findsOneWidget);
    expect(find.text('Yayında'), findsOneWidget);
    expect(find.text('Kapalı'), findsOneWidget);
    expect(find.text('3'), findsOneWidget);
    await app.dispose(tester);
  });

  testWidgets('ilan ekranı istatistikleri ve puana göre sıralı adayları gösterir', (tester) async {
    await open(tester);
    await tap(tester, find.text('Java Geliştirici'));

    expect(semanticsLabel('Ortalama puan: 100 üzerinden 72'), findsOneWidget);
    expect(find.text('5 başvuru'), findsOneWidget);
    expect(semanticsLabel('75-100 puan: 2 başvuru'), findsOneWidget);
    expect(find.text('Ayşe Kara'), findsOneWidget);
    expect(find.text('Puanı kontrol et'), findsOneWidget);
    expect(requests('GET', '/applications').last.queryParameters['sort'], 'aiMatchScore,desc');
    await app.dispose(tester);
  });

  testWidgets('durum süzgeci seçilen durumu backend’den ister', (tester) async {
    await open(tester);
    await tap(tester, find.text('Java Geliştirici'));
    await tap(tester, find.widgetWithText(ChoiceChip, 'Çağrılan'));

    expect(requests('GET', '/applications').last.queryParameters['status'], 'SHORTLISTED');
    await app.dispose(tester);
  });

  testWidgets('ilan onaydan sonra kapatılır ve yeniden yayına alınabilir', (tester) async {
    routes.on('PATCH /jobs/1/status', (RequestOptions options) {
      final active = (options.data as Map)['active'] as bool;
      return FakeReply(200, jobJson(active: active));
    });
    await open(tester);
    await tap(tester, find.text('Java Geliştirici'));

    await tap(tester, find.widgetWithText(OutlinedButton, 'İlanı kapat'));
    expect(find.text('İlan kapatılsın mı?'), findsOneWidget);
    await tap(tester, find.widgetWithText(FilledButton, 'İlanı kapat'));

    expect((requests('PATCH', '/jobs/1/status').single.data as Map)['active'], isFalse);
    expect(find.widgetWithText(OutlinedButton, 'Yeniden yayına al'), findsOneWidget);

    // Yeniden yayına almak onay istemez
    await tap(tester, find.widgetWithText(OutlinedButton, 'Yeniden yayına al'));
    expect((requests('PATCH', '/jobs/1/status').last.data as Map)['active'], isTrue);
    await app.dispose(tester);
  });

  testWidgets('aday mülakata çağrılır; ardından yalnızca reddetme seçeneği kalır', (tester) async {
    var status = 'ANALYZED';
    routes
      ..on(
        'GET /applications/10',
        (RequestOptions _) => FakeReply(200, {
          ...detailJson(status: status, score: 91),
          'candidateFullName': 'Ayşe Kara',
          'suspiciousScore': true,
        }),
      )
      ..on('GET /interviews', const FakeReply(200, []))
      ..on('PATCH /applications/10/status', (RequestOptions options) {
        status = (options.data as Map)['status'] as String;
        return FakeReply(200, applicationJson(status: status));
      });
    await open(tester);
    await tap(tester, find.text('Java Geliştirici'));
    await tap(tester, find.text('Ayşe Kara'));

    expect(find.textContaining('orantısız yüksek'), findsOneWidget);
    // Proje doğrulama soruları İK ekranında gösterilir
    expect(find.text('İK sorusu'), findsOneWidget);

    await tap(tester, find.widgetWithText(FilledButton, 'Mülakata çağır'));
    expect((requests('PATCH', '/applications/10/status').single.data as Map)['status'], 'SHORTLISTED');
    expect(find.text('Aday mülakata çağrıldı.'), findsOneWidget);
    expect(find.widgetWithText(FilledButton, 'Mülakata çağır'), findsNothing);
    expect(find.widgetWithText(OutlinedButton, 'Reddet'), findsOneWidget);
    await app.dispose(tester);
  });

  testWidgets('adayın paylaştığı mülakat raporu görünür', (tester) async {
    final turns = [for (var i = 1; i <= 5; i++) turnJson(i, answer: 'Cevap $i', score: 70)];
    routes
      ..on(
        'GET /applications/10',
        FakeReply(200, {...detailJson(score: 91), 'candidateFullName': 'Ayşe Kara'}),
      )
      ..on(
        'GET /interviews',
        FakeReply(200, [sessionJson(status: 'COMPLETED', turns: turns, overall: 70, shared: true)]),
      );
    await open(tester);
    await tap(tester, find.text('Java Geliştirici'));
    await tap(tester, find.text('Ayşe Kara'));

    expect(find.text('Mülakat raporu'), findsOneWidget);
    expect(find.text('Temel kavramlar sağlam.'), findsOneWidget);
    expect(find.text('5. soru'), findsOneWidget);
    await app.dispose(tester);
  });

  testWidgets('İK başarısız analizi yeniden başlatabilir', (tester) async {
    routes
      ..on('GET /applications/10', FakeReply(200, detailJson(status: 'FAILED', score: null)))
      ..on(
        'POST /applications/10/reanalyze',
        FakeReply(200, applicationJson(status: 'PROCESSING', score: null)),
      );
    await open(tester);
    await tap(tester, find.text('Java Geliştirici'));
    await tap(tester, find.text('Ayşe Kara'));

    await tap(tester, find.text('Analizi yeniden dene'));
    expect(requests('POST', '/applications/10/reanalyze'), hasLength(1));
    expect(find.text('Analiz yeniden başlatıldı.'), findsOneWidget);
    await app.dispose(tester);
  });

  testWidgets('ilana ait analiz bitince adaylar ve istatistikler yenilenir', (tester) async {
    await open(tester);
    await tap(tester, find.text('Java Geliştirici'));
    final before = requests('GET', '/jobs/1/stats').length;

    app.sse.send(SseEventType.applicationAnalyzed.wireName, {
      'applicationId': 12,
      'jobId': 1,
      'jobTitle': 'Java Geliştirici',
      'status': 'ANALYZED',
      'aiMatchScore': 55,
      'errorMessage': null,
    });
    await tester.pumpAndSettle();

    expect(requests('GET', '/jobs/1/stats').length, greaterThan(before));
    await app.dispose(tester);
  });
}
