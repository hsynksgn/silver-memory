import 'dart:convert';

import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../support/candidate_fixtures.dart';
import '../support/fakes.dart';

/// Mobil İK eklemeleri (2026-12-14): yeni ilan, ilan düzenleme, ilan bilgileri ve adayın CV'sini indirme.
void main() {
  late Routes routes;
  late TestApp app;

  setUp(() {
    routes = Routes()
      ..on('GET /jobs/mine', FakeReply(200, pageJson([recruiterJobJson()])))
      ..on('GET /jobs/1', FakeReply(200, jobJson()))
      ..on('GET /jobs/1/stats', FakeReply(200, statsJson()))
      ..on(
        'GET /applications',
        FakeReply(
          200,
          pageJson([
            {...applicationJson(id: 10, score: 91), 'candidateFullName': 'Ayşe Kara'},
          ]),
        ),
      )
      ..on(
        'GET /applications/10',
        FakeReply(200, {...detailJson(score: 91), 'candidateFullName': 'Ayşe Kara'}),
      )
      ..on('GET /interviews', const FakeReply(200, []));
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

  Finder field(String label) => find.widgetWithText(TextField, label);

  Future<void> type(WidgetTester tester, String label, String text) async {
    await tester.ensureVisible(field(label));
    await tester.enterText(field(label), text);
    await tester.pump();
  }

  List<RequestOptions> requests(String method, String path) =>
      app.adapter.requests.where((r) => r.method == method && r.path == path).toList();

  group('yeni ilan', () {
    testWidgets('boş form gönderilmez; her alanın altında hata görünür', (tester) async {
      await open(tester);
      await tap(tester, find.text('Yeni ilan'));
      await type(tester, 'En az deneyim (yıl)', '');
      await tap(tester, find.text('İlanı yayınla'));

      expect(find.text('Pozisyon başlığı boş olamaz'), findsOneWidget);
      expect(find.text('Şirket adı boş olamaz'), findsOneWidget);
      expect(find.text('Minimum deneyim yılı girilmelidir'), findsOneWidget);
      expect(find.text('En az bir yetkinlik girilmelidir'), findsOneWidget);
      expect(find.text('İlan açıklaması boş olamaz'), findsOneWidget);
      expect(requests('POST', '/jobs'), isEmpty);
      await app.dispose(tester);
    });

    testWidgets('ilan yayınlanır ve yeni ilanın ekranı açılır', (tester) async {
      final created = jobJson(id: 7, title: 'Flutter Geliştirici');
      routes
        ..on('POST /jobs', FakeReply(201, created))
        ..on('GET /jobs/7', FakeReply(200, created))
        ..on('GET /jobs/7/stats', FakeReply(200, statsJson()));
      await open(tester);
      await tap(tester, find.text('Yeni ilan'));

      await type(tester, 'Pozisyon', '  Flutter Geliştirici ');
      await type(tester, 'Şirket', 'Mavi Yazılım');
      await type(tester, 'En az deneyim (yıl)', '3');
      // Virgül yazınca değerler etiket olur; tekrarlar (büyük/küçük harf farkı) eklenmez
      await type(tester, 'Yetkinlik ekle', 'Dart, Flutter, dart,');
      expect(find.widgetWithText(InputChip, 'Dart'), findsOneWidget);
      expect(find.widgetWithText(InputChip, 'Flutter'), findsOneWidget);
      // Kutuda kalan değer gönderirken eklenir
      await type(tester, 'Yetkinlik ekle', 'Firebase');
      await type(tester, 'İlan metni', 'Mobil ekibimize katılacak geliştirici arıyoruz.');
      await tap(tester, find.text('İlanı yayınla'));

      final body = requests('POST', '/jobs').single.data as Map;
      expect(body, {
        'title': 'Flutter Geliştirici',
        'companyName': 'Mavi Yazılım',
        'description': 'Mobil ekibimize katılacak geliştirici arıyoruz.',
        'requiredSkills': ['Dart', 'Flutter', 'Firebase'],
        'minExperienceYears': 3,
      });
      // Yeni ilanın ekranı (istatistik + adaylar) açıldı
      expect(find.text('İstatistikler'), findsOneWidget);
      expect(find.text('Flutter Geliştirici'), findsOneWidget);
      expect(requests('GET', '/jobs/7/stats'), hasLength(1));
      await app.dispose(tester);
    });

    testWidgets('etiketin çarpısı yetkinliği kaldırır', (tester) async {
      await open(tester);
      await tap(tester, find.text('Yeni ilan'));
      await type(tester, 'Yetkinlik ekle', 'Java,');
      await tap(tester, find.byTooltip('Java yetkinliğini kaldır'));

      expect(find.widgetWithText(InputChip, 'Java'), findsNothing);
      await app.dispose(tester);
    });

    testWidgets('backend’in liste elemanı hatası yetkinlik alanında gösterilir', (tester) async {
      routes.on(
        'POST /jobs',
        FakeReply(
          400,
          errorBody(400, 'VALIDATION_ERROR', 'Gönderilen bilgiler geçersiz.', [
            {'field': 'requiredSkills[0]', 'message': 'Yetkinlik boş olamaz'},
          ]),
        ),
      );
      await open(tester);
      await tap(tester, find.text('Yeni ilan'));
      await type(tester, 'Pozisyon', 'Backend');
      await type(tester, 'Şirket', 'Mavi');
      await type(tester, 'Yetkinlik ekle', 'Java,');
      await type(tester, 'İlan metni', 'Açıklama');
      await tap(tester, find.text('İlanı yayınla'));

      expect(find.text('Yetkinlik boş olamaz'), findsOneWidget);
      expect(find.text('Gönderilen bilgiler geçersiz.'), findsNothing);
      await app.dispose(tester);
    });

    testWidgets('yazılmış form geri gidince onay ister', (tester) async {
      await open(tester);
      await tap(tester, find.text('Yeni ilan'));
      await type(tester, 'Pozisyon', 'Yarım ilan');
      await tap(tester, find.byTooltip('Geri'));

      expect(find.text('Değişiklikler kaydedilmedi'), findsOneWidget);
      await tap(tester, find.text('Düzenlemeye dön'));
      expect(find.text('İlanı yayınla'), findsOneWidget);

      await tap(tester, find.byTooltip('Geri'));
      await tap(tester, find.widgetWithText(FilledButton, 'Çık'));
      expect(find.text('İlanların'), findsOneWidget);
      expect(requests('POST', '/jobs'), isEmpty);
      await app.dispose(tester);
    });
  });

  group('ilan düzenleme', () {
    testWidgets('ilan bilgileri görünür; düzenleme mevcut değerlerle açılır ve PUT gönderir', (tester) async {
      routes.on('PUT /jobs/1', (RequestOptions options) {
        final body = options.data as Map;
        return FakeReply(200, {
          ...jobJson(),
          'title': body['title'],
          'requiredSkills': body['requiredSkills'],
        });
      });
      await open(tester);
      await tap(tester, find.text('Java Geliştirici'));

      expect(find.text('İlan bilgileri'), findsOneWidget);
      expect(find.text('En az 2 yıl deneyim'), findsOneWidget);
      expect(
        find.text('Spring Boot ile REST servisleri geliştirecek ekip arkadaşı arıyoruz.'),
        findsOneWidget,
      );

      await tap(tester, find.text('İlanı düzenle'));
      expect(find.widgetWithText(InputChip, 'PostgreSQL'), findsOneWidget);
      expect(tester.widget<TextField>(field('Pozisyon')).controller!.text, 'Java Geliştirici');

      await type(tester, 'Pozisyon', 'Kıdemli Java Geliştirici');
      await tap(tester, find.byTooltip('PostgreSQL yetkinliğini kaldır'));
      await tap(tester, find.text('Değişiklikleri kaydet'));

      final body = requests('PUT', '/jobs/1').single.data as Map;
      expect(body['title'], 'Kıdemli Java Geliştirici');
      expect(body['requiredSkills'], ['Java', 'Spring Boot']);
      expect(body['minExperienceYears'], 2);
      // Form kapandı, ilan ekranı güncel başlığı gösteriyor
      expect(find.text('Kıdemli Java Geliştirici'), findsOneWidget);
      expect(find.text('Değişiklikleri kaydet'), findsNothing);
      await app.dispose(tester);
    });
  });

  group('CV indirme', () {
    Future<void> openCandidate(WidgetTester tester) async {
      await open(tester);
      await tap(tester, find.text('Java Geliştirici'));
      await tap(tester, find.text('Ayşe Kara'));
    }

    testWidgets('CV indirilir ve backend’in verdiği Türkçe adla kaydedilir', (tester) async {
      routes.on(
        'GET /applications/10/cv',
        const FakeReply(200, '%PDF-1.4 test', {
          'content-disposition': "attachment; filename*=UTF-8''Ay%C5%9Fe%20Kara%20CV.pdf",
        }),
      );
      await openCandidate(tester);
      await tap(tester, find.text('CV’yi indir'));

      expect(requests('GET', '/applications/10/cv').single.responseType, ResponseType.bytes);
      expect(app.savedFiles.keys, ['Ayşe Kara CV.pdf']);
      expect(utf8.decode(app.savedFiles['Ayşe Kara CV.pdf']!), '%PDF-1.4 test');
      expect(find.text('CV kaydedildi (Ayşe Kara CV.pdf).'), findsOneWidget);
      await app.dispose(tester);
    });

    testWidgets('kaydetme penceresinden vazgeçilirse mesaj çıkmaz', (tester) async {
      routes.on('GET /applications/10/cv', const FakeReply(200, '%PDF-1.4'));
      app.cancelSave = true;
      await openCandidate(tester);
      await tap(tester, find.text('CV’yi indir'));

      expect(app.savedFiles, isEmpty);
      expect(find.textContaining('CV kaydedildi'), findsNothing);
      await app.dispose(tester);
    });

    testWidgets('başkasının başvurusu (404) backend’in Türkçe mesajıyla bildirilir', (tester) async {
      // Bayt olarak istenen yanıtta hata gövdesi de bayt gelir; JSON mesajı yine okunmalı
      routes.on(
        'GET /applications/10/cv',
        FakeReply(404, errorBody(404, 'RESOURCE_NOT_FOUND', 'Başvuru bulunamadı.')),
      );
      await openCandidate(tester);
      await tap(tester, find.text('CV’yi indir'));

      expect(find.text('Başvuru bulunamadı.'), findsOneWidget);
      expect(app.savedFiles, isEmpty);
      await app.dispose(tester);
    });
  });
}
