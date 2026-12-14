import 'package:ai_hire_mobile/core/api/candidate_api.dart';
import 'package:ai_hire_mobile/core/models/user.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../support/candidate_fixtures.dart';
import '../support/fakes.dart';

/// Aday ekranları (6b): öneriler, profil CV'si, ilan arama ve başvuru, başvurularım, başvuru detayı, mülakat.
/// Backend sahte; istekler gerçek ApiClient'tan geçer.
void main() {
  late Routes routes;
  late TestApp app;

  setUp(() {
    routes = Routes()
      ..on('GET /applications/my', FakeReply(200, pageJson([])))
      ..on('GET /jobs', FakeReply(200, pageJson([jobJson()])));
    app = TestApp(handler: routes.handle);
  });

  /// Aday olarak oturum açıp ana ekranı açar.
  Future<void> open(WidgetTester tester, {bool hasCv = false}) async {
    await app.pump(tester);
    await app.signInDirectly(tester);
    if (hasCv) {
      await app.session.updateUser(User.fromJson({...userJson(), 'hasProfileCv': true}));
      await tester.pumpAndSettle();
    }
  }

  Future<void> tap(WidgetTester tester, Finder finder) async {
    await tester.ensureVisible(finder);
    await tester.pumpAndSettle();
    await tester.tap(finder);
    await tester.pumpAndSettle();
  }

  /// Dönen gösterge (analiz sürüyor) varken ekran hiç "durulmaz"; birkaç kare ilerletmek yeter.
  Future<void> frames(WidgetTester tester) async {
    for (var i = 0; i < 10; i++) {
      await tester.pump(const Duration(milliseconds: 100));
    }
  }

  Future<void> tapWithSpinner(WidgetTester tester, Finder finder) async {
    await tester.ensureVisible(finder);
    await frames(tester);
    await tester.tap(finder);
    await frames(tester);
  }

  Future<void> openTab(WidgetTester tester, String label) =>
      tap(tester, find.descendant(of: find.byType(NavigationBar), matching: find.text(label)));

  List<RequestOptions> requests(String method, String path) =>
      app.adapter.requests.where((r) => r.method == method && r.path == path).toList();

  testWidgets('profil CV’si yoksa öneriler CV yüklemeye yönlendirir', (tester) async {
    await open(tester);

    expect(find.text('Önce profil CV’ni yükle'), findsOneWidget);
    expect(requests('GET', '/jobs/recommended'), isEmpty);

    await tap(tester, find.widgetWithText(FilledButton, 'Profil CV’ni yükle'));
    expect(find.text('Henüz profil CV’si yüklemedin'), findsOneWidget);
    await app.dispose(tester);
  });

  testWidgets('profil CV’si varsa önerilen ilanlar yakınlık yüzdesiyle listelenir', (tester) async {
    routes.on(
      'GET /jobs/recommended',
      FakeReply(200, [
        {'job': jobJson(), 'similarity': 0.824},
      ]),
    );
    await open(tester, hasCv: true);

    expect(find.text('Java Geliştirici'), findsWidgets);
    expect(find.text('%82'), findsOneWidget);
    await app.dispose(tester);
  });

  testWidgets('profil CV’si yüklenince oturumdaki kullanıcı güncellenir', (tester) async {
    routes.on('POST /users/me/cv', FakeReply(200, {...userJson(), 'hasProfileCv': true}));
    routes.on('GET /jobs/recommended', const FakeReply(200, []));
    await open(tester);
    await openTab(tester, 'Profil');

    app.nextPdf = const PdfFile(name: 'cv.pdf', bytes: [37, 80, 68, 70]);
    await tap(tester, find.widgetWithText(FilledButton, 'CV yükle (PDF)'));

    final upload = requests('POST', '/users/me/cv').single;
    // Backend yanıttan önce CV'yi yapay zekâyla vektöre çevirir: süre sınırı 120 sn, istemci 150 sn bekler
    expect(upload.receiveTimeout, const Duration(seconds: 150));
    expect(upload.data, isA<FormData>());
    expect((upload.data as FormData).files.single.value.filename, 'cv.pdf');
    expect(find.textContaining('Profil CV’n güncellendi'), findsOneWidget);
    expect(app.session.user!.hasProfileCv, isTrue);
    await app.dispose(tester);
  });

  testWidgets('PDF olmayan dosya gönderilmeden reddedilir', (tester) async {
    await open(tester);
    await openTab(tester, 'Profil');

    app.nextPdf = const PdfFile(name: 'cv.docx', bytes: [1, 2, 3]);
    await tap(tester, find.widgetWithText(FilledButton, 'CV yükle (PDF)'));

    expect(find.text('Yalnızca PDF dosyası yükleyebilirsin.'), findsOneWidget);
    expect(requests('POST', '/users/me/cv'), isEmpty);
    await app.dispose(tester);
  });

  testWidgets('ilan araması başlık filtresiyle istenir', (tester) async {
    await open(tester);
    await openTab(tester, 'İlanlar');
    expect(find.text('Java Geliştirici'), findsOneWidget);

    await tester.enterText(find.byType(TextField), 'Flutter');
    await tester.testTextInput.receiveAction(TextInputAction.search);
    await tester.pumpAndSettle();

    expect(requests('GET', '/jobs').last.queryParameters['title'], 'Flutter');
    await app.dispose(tester);
  });

  testWidgets('PDF CV ile başvuru gönderilir ve başvuru detayı açılır', (tester) async {
    routes
      ..on('GET /jobs/1', FakeReply(200, jobJson()))
      ..on('POST /applications/apply', FakeReply(201, applicationJson(status: 'PROCESSING', score: null)))
      ..on('GET /applications/10', FakeReply(200, detailJson(status: 'PROCESSING', score: null)));
    await open(tester);
    await openTab(tester, 'İlanlar');
    await tap(tester, find.text('Java Geliştirici'));

    app.nextPdf = const PdfFile(name: 'ozgecmis.pdf', bytes: [37, 80, 68, 70]);
    await tap(tester, find.widgetWithText(FilledButton, 'PDF CV seç'));
    expect(find.text('ozgecmis.pdf'), findsOneWidget);
    await tapWithSpinner(tester, find.widgetWithText(FilledButton, 'Başvur'));

    final form = requests('POST', '/applications/apply').single.data as FormData;
    expect(form.fields.single.key, 'jobId');
    expect(form.fields.single.value, '1');
    expect(form.files.single.value.filename, 'ozgecmis.pdf');
    expect(find.textContaining('Başvurun alındı'), findsOneWidget);
    expect(find.text('Analiz ediliyor'), findsOneWidget);
    await app.dispose(tester);
  });

  testWidgets('ilan ekranında CV kontrolü raporu gösterilir ve aynı CV ile başvurulur', (tester) async {
    var applied = false;
    routes
      ..on('GET /jobs/1', FakeReply(200, jobJson()))
      ..on(
        'GET /applications/my',
        (RequestOptions _) =>
            FakeReply(200, pageJson(applied ? [applicationJson(status: 'PROCESSING', score: null)] : [])),
      )
      ..on('POST /applications/cv-check', FakeReply(200, cvCheckJson()))
      ..on('POST /applications/apply', (RequestOptions _) {
        applied = true;
        return FakeReply(201, applicationJson(status: 'PROCESSING', score: null));
      });
    await open(tester);
    await openTab(tester, 'İlanlar');
    await tap(tester, find.text('Java Geliştirici'));

    app.nextPdf = const PdfFile(name: 'ozgecmis.pdf', bytes: [37, 80, 68, 70]);
    await tapWithSpinner(tester, find.widgetWithText(OutlinedButton, 'Önce CV’mi kontrol et'));

    final check = requests('POST', '/applications/cv-check').single;
    expect(check.sendTimeout, const Duration(seconds: 60));
    expect(check.receiveTimeout, const Duration(seconds: 150));
    final checkForm = check.data as FormData;
    expect(checkForm.fields.single.key, 'jobId');
    expect(checkForm.fields.single.value, '1');
    expect(checkForm.files.single.value.filename, 'ozgecmis.pdf');
    for (final title in [
      'Genel tablo',
      'İlanın şartları',
      'ATS uygunluğu',
      'Yapılacaklar',
      'Mülakatta sorulabilecekler',
    ]) {
      expect(find.text(title), findsOneWidget, reason: title);
    }
    expect(find.text('Başvurmaya değer; iki eksiği kapatırsan güçlü bir aday olursun.'), findsOneWidget);
    expect(find.text('Teknik yetkinlik'), findsOneWidget);
    expect(find.text('Karşılanıyor'), findsOneWidget);
    expect(find.text('Kısmen'), findsOneWidget);
    expect(find.text('Eksik'), findsOneWidget);
    expect(find.text('CV’de karşılığı yok.'), findsOneWidget);
    // Bulunmayan anahtar kelime ekran okuyucuya "CV’de yok" diye okunur
    final semantics = tester.ensureSemantics();
    await tester.ensureVisible(find.text('Anahtar kelimeler'));
    await tester.pumpAndSettle();
    expect(find.bySemanticsLabel('PostgreSQL (zorunlu): CV’de yok'), findsOneWidget);
    semantics.dispose();
    expect(find.text('Nasıl hesaplandı: anahtar kelime kapsamı %60, biçim kontrolleri %40.'), findsOneWidget);
    // Alıntısız öneride yalnızca "Öneri:", alıntılıda "Önce:" ve "Sonra:"
    expect(find.text('Öneri:'), findsOneWidget);
    expect(find.text('Önce:'), findsOneWidget);
    expect(find.text('Sonra:'), findsOneWidget);
    // Yüksek öncelikli öneri önce gelir
    expect(
      tester.getTopLeft(find.text('Proje sonuçlarını sayıyla yaz')).dy,
      lessThan(tester.getTopLeft(find.text('Özet bölümü ekle')).dy),
    );

    await tapWithSpinner(tester, find.widgetWithText(FilledButton, 'Bu CV ile başvur'));

    final form = requests('POST', '/applications/apply').single.data as FormData;
    expect(form.fields.single.value, '1');
    expect(form.files.single.value.filename, 'ozgecmis.pdf');
    expect(find.text('Genel tablo'), findsNothing);
    expect(find.text('Bu ilana başvurdun'), findsOneWidget);
    expect(find.widgetWithText(FilledButton, 'Başvurunu gör'), findsOneWidget);
    await app.dispose(tester);
  });

  testWidgets('CV kontrolünde after metni boş öneride öneri kutusu çıkmaz', (tester) async {
    final json = cvCheckJson();
    final improvements = (json['improvements'] as List).cast<Map<String, dynamic>>();
    json['improvements'] = [
      for (final i in improvements) {...i, 'after': ' '},
    ];
    routes
      ..on('GET /jobs/1', FakeReply(200, jobJson()))
      ..on('POST /applications/cv-check', FakeReply(200, json));
    await open(tester);
    await openTab(tester, 'İlanlar');
    await tap(tester, find.text('Java Geliştirici'));

    app.nextPdf = const PdfFile(name: 'ozgecmis.pdf', bytes: [37, 80, 68, 70]);
    await tapWithSpinner(tester, find.widgetWithText(OutlinedButton, 'Önce CV’mi kontrol et'));

    expect(find.text('Yapılacaklar'), findsOneWidget);
    expect(find.text('Proje sonuçlarını sayıyla yaz'), findsOneWidget);
    expect(find.text('Önce:'), findsOneWidget);
    expect(find.text('Öneri:'), findsNothing);
    expect(find.text('Sonra:'), findsNothing);
    await app.dispose(tester);
  });

  testWidgets('daha önce başvurulan ilanda başvuru düğmesi yerine mevcut başvuru gösterilir', (tester) async {
    routes
      ..on('GET /jobs/1', FakeReply(200, jobJson()))
      ..on('GET /applications/my', FakeReply(200, pageJson([applicationJson(status: 'WITHDRAWN')])));
    await open(tester);
    await openTab(tester, 'İlanlar');
    await tap(tester, find.text('Java Geliştirici'));

    expect(find.text('Bu ilana başvurdun'), findsOneWidget);
    expect(find.widgetWithText(FilledButton, 'Başvurunu gör'), findsOneWidget);
    expect(find.widgetWithText(FilledButton, 'PDF CV seç'), findsNothing);
    await app.dispose(tester);
  });

  testWidgets('analiz bitince canlı bildirimle başvuru listesi yenilenir ve duyurulur', (tester) async {
    var analyzed = false;
    routes.on(
      'GET /applications/my',
      (RequestOptions _) => FakeReply(
        200,
        pageJson([
          applicationJson(status: analyzed ? 'ANALYZED' : 'PROCESSING', score: analyzed ? 81 : null),
        ]),
      ),
    );
    // Başvurularım sekmesi girişte kurulur ve dönen gösterge içerir: ekran durulmaz, kareler elle ilerletilir
    await app.pump(tester);
    await app.session.signIn(AuthResponse.fromJson(authJson()));
    await frames(tester);
    await tapWithSpinner(
      tester,
      find.descendant(of: find.byType(NavigationBar), matching: find.text('Başvurularım')),
    );
    expect(find.text('Analiz ediliyor'), findsOneWidget);

    analyzed = true;
    app.sse.send('APPLICATION_ANALYZED', {
      'applicationId': 10,
      'jobId': 1,
      'jobTitle': 'Java Geliştirici',
      'status': 'ANALYZED',
      'aiMatchScore': 81,
      'errorMessage': null,
    });
    await frames(tester);

    expect(find.text('Değerlendirme bekliyor'), findsOneWidget);
    expect(find.textContaining('analizi hazır: 81 puan'), findsOneWidget);
    // Bildirim kısa süre sonra kendiliğinden kapanır (eylem düğmesi olsa da ekranda kalmaz)
    await tester.pump(const Duration(seconds: 7));
    await frames(tester);
    expect(find.textContaining('analizi hazır'), findsNothing);
    await app.dispose(tester);
  });

  testWidgets('başvuru detayında analiz ve yol haritası; hafta işaretlenince ilerleme saklanır', (
    tester,
  ) async {
    routes
      ..on('GET /applications/my', FakeReply(200, pageJson([applicationJson()])))
      ..on('GET /applications/10', FakeReply(200, detailJson()))
      ..on('GET /interviews', const FakeReply(200, []));
    await open(tester);
    await openTab(tester, 'Başvurularım');
    await tap(tester, find.text('Java Geliştirici'));

    expect(find.text('Java ve Spring deneyimin ilanla örtüşüyor.'), findsOneWidget);
    expect(find.text('PostgreSQL'), findsOneWidget);
    // Proje doğrulama soruları İK içindir; adaya gösterilmez
    expect(find.text('İK sorusu'), findsNothing);
    expect(find.text('0/4 hafta'), findsOneWidget);

    await tap(tester, find.bySemanticsLabel('1. haftayı tamamladım'));
    expect(find.text('1/4 hafta'), findsOneWidget);
    expect(app.store.values['ai-hire.roadmap.1.10'], '[1]');
    await app.dispose(tester);
  });

  testWidgets('başvuru onaydan sonra geri çekilir', (tester) async {
    var withdrawn = false;
    routes
      ..on('GET /applications/my', FakeReply(200, pageJson([applicationJson()])))
      ..on(
        'GET /applications/10',
        (RequestOptions _) => FakeReply(200, detailJson(status: withdrawn ? 'WITHDRAWN' : 'ANALYZED')),
      )
      ..on('GET /interviews', const FakeReply(200, []))
      ..on('PATCH /applications/10/withdraw', (RequestOptions _) {
        withdrawn = true;
        return FakeReply(200, applicationJson(status: 'WITHDRAWN'));
      });
    await open(tester);
    await openTab(tester, 'Başvurularım');
    await tap(tester, find.text('Java Geliştirici'));

    await tap(tester, find.text('Başvuruyu geri çek'));
    expect(find.text('Başvuru geri çekilsin mi?'), findsOneWidget);
    await tap(tester, find.widgetWithText(FilledButton, 'Geri çek'));

    expect(requests('PATCH', '/applications/10/withdraw'), hasLength(1));
    expect(find.text('Bu başvuruyu geri çektin.'), findsOneWidget);
    expect(find.text('Başvuruyu geri çek'), findsNothing);
    await app.dispose(tester);
  });

  testWidgets('başarısız analiz yeniden denenebilir', (tester) async {
    routes
      ..on('GET /applications/my', FakeReply(200, pageJson([applicationJson(status: 'FAILED', score: null)])))
      ..on('GET /applications/10', FakeReply(200, detailJson(status: 'FAILED', score: null)))
      ..on(
        'POST /applications/10/reanalyze',
        FakeReply(200, applicationJson(status: 'PROCESSING', score: null)),
      );
    await open(tester);
    await openTab(tester, 'Başvurularım');
    await tap(tester, find.text('Java Geliştirici'));

    expect(find.text('CV metni okunamadı.'), findsOneWidget);
    await tap(tester, find.text('Analizi yeniden dene'));
    expect(requests('POST', '/applications/10/reanalyze'), hasLength(1));
    await app.dispose(tester);
  });

  testWidgets('mülakat: cevap gönderilir, geri bildirim gelir, sonraki soruya geçilir', (tester) async {
    routes
      ..on('GET /applications/my', FakeReply(200, pageJson([applicationJson()])))
      ..on('GET /applications/10', FakeReply(200, detailJson()))
      ..on('GET /interviews', const FakeReply(200, []))
      ..on('POST /interviews/start/10', FakeReply(201, sessionJson()))
      ..on('GET /interviews/50', FakeReply(200, sessionJson()))
      ..on(
        'POST /interviews/50/answer',
        FakeReply(200, {
          'evaluatedTurn': turnJson(1, answer: 'Servis katmanında', score: 72),
          'nextTurn': turnJson(2),
          'sessionStatus': 'IN_PROGRESS',
          'nextDifficulty': 'HARD',
          'overallScore': null,
        }),
      );
    await open(tester);
    await openTab(tester, 'Başvurularım');
    await tap(tester, find.text('Java Geliştirici'));
    await tap(tester, find.text('Mülakat simülasyonunu başlat'));

    expect(find.text('Soru 1 / 5'), findsOneWidget);
    expect(find.textContaining('1. soru: Bir REST'), findsOneWidget);
    await tester.enterText(find.widgetWithText(TextField, 'Cevabın'), 'Servis katmanında');
    await tap(tester, find.widgetWithText(FilledButton, 'Cevabı gönder'));

    final body = requests('POST', '/interviews/50/answer').single.data as Map;
    expect(body['turnNumber'], 1);
    expect(body['answer'], 'Servis katmanında');
    expect(find.text('1. cevabın değerlendirildi'), findsOneWidget);
    expect(find.text('İzolasyon seviyeleri'), findsOneWidget);

    await tap(tester, find.widgetWithText(FilledButton, 'Sonraki soru'));
    expect(find.text('Soru 2 / 5'), findsOneWidget);
    expect(find.text('Zor'), findsOneWidget);
    await app.dispose(tester);
  });

  testWidgets('tamamlanan mülakat raporu İK ile paylaşılır', (tester) async {
    final turns = [for (var i = 1; i <= 5; i++) turnJson(i, answer: 'Cevap $i', score: 70)];
    routes
      ..on('GET /applications/my', FakeReply(200, pageJson([applicationJson()])))
      ..on('GET /applications/10', FakeReply(200, detailJson()))
      ..on('GET /interviews', FakeReply(200, [sessionJson(status: 'COMPLETED', turns: turns, overall: 70)]))
      ..on('GET /interviews/50', FakeReply(200, sessionJson(status: 'COMPLETED', turns: turns, overall: 70)))
      ..on(
        'PATCH /interviews/50/share',
        FakeReply(200, sessionJson(status: 'COMPLETED', turns: turns, overall: 70, shared: true)),
      );
    await open(tester);
    await openTab(tester, 'Başvurularım');
    await tap(tester, find.text('Java Geliştirici'));
    expect(find.text('2 oturum hakkın var'), findsOneWidget);

    await tap(tester, find.textContaining('Tamamlandı'));
    expect(find.text('Mülakat raporun'), findsOneWidget);
    expect(find.text('Temel kavramlar sağlam.'), findsOneWidget);

    await tap(tester, find.byType(Switch));
    expect((requests('PATCH', '/interviews/50/share').single.data as Map)['shared'], isTrue);
    expect(find.text('Rapor İK ile paylaşıldı.'), findsOneWidget);

    // Rapordan geri düğmesiyle başvuru detayına dönülür
    await tap(tester, find.byTooltip('Geri').last);
    expect(find.text('Mülakat simülasyonu'), findsOneWidget);
    await app.dispose(tester);
  });
}
