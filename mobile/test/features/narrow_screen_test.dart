import 'dart:io';

import 'package:ai_hire_mobile/core/api/candidate_api.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';

import '../support/candidate_fixtures.dart';
import '../support/fakes.dart';

/// Dar ekran (320 px, küçük Android telefon) ve büyük yazı ayarı (%130) için taşma testi. Flutter testlerinin
/// varsayılan yazı tipi her harfi kare çizer ve genişliği abartır; gerçek ölçü için gömülü yazı tipleri yüklenir.
/// Taşma (RenderFlex overflow) testi başarısız sayar.
/// Bant başlığında ve eyebrow'da taşma denetimi için uzun ilan başlığı.
const _longTitle = 'Kıdemli Veri Mühendisi (Dağıtık Sistemler ve Gerçek Zamanlı Veri Hatları)';

void main() {
  setUpAll(() async {
    const families = {
      'PublicSans': ['Regular', 'SemiBold', 'Bold', 'ExtraBold'],
      'BricolageGrotesque': ['Regular', 'SemiBold', 'Bold', 'ExtraBold'],
    };
    for (final MapEntry(key: family, value: weights) in families.entries) {
      final loader = FontLoader(family);
      for (final weight in weights) {
        final bytes = File('assets/fonts/$family-$weight.ttf').readAsBytesSync();
        loader.addFont(Future.value(ByteData.sublistView(bytes)));
      }
      await loader.load();
    }
  });

  /// Ekranı 320 px genişliğe ve verilen yazı ölçeğine ayarlar.
  void narrowScreen(WidgetTester tester, double textScale) {
    tester.view.physicalSize = const Size(320, 640);
    tester.view.devicePixelRatio = 1;
    tester.platformDispatcher.textScaleFactorTestValue = textScale;
    addTearDown(tester.view.reset);
    addTearDown(tester.platformDispatcher.clearTextScaleFactorTestValue);
  }

  Future<void> tap(WidgetTester tester, Finder finder) async {
    await tester.ensureVisible(finder);
    await tester.pumpAndSettle();
    await tester.tap(finder);
    await tester.pumpAndSettle();
  }

  /// Uzun ekranı sonuna kadar kaydırır: alttaki bileşenler de çizilip ölçülsün.
  Future<void> scrollToEnd(WidgetTester tester) async {
    await tester.drag(find.byType(Scrollable).first, const Offset(0, -4000));
    await tester.pumpAndSettle();
  }

  for (final textScale in [1.0, 1.3]) {
    testWidgets('aday ekranları 320 px genişlikte taşmaz (yazı ölçeği $textScale)', (tester) async {
      narrowScreen(tester, textScale);
      final routes = Routes()
        ..on('GET /applications/my', FakeReply(200, pageJson([applicationJson()])))
        ..on('GET /applications/10', FakeReply(200, detailJson()))
        ..on('GET /interviews', const FakeReply(200, []))
        ..on('GET /jobs', FakeReply(200, pageJson([jobJson(), jobJson(id: 2, title: _longTitle)])))
        ..on('GET /jobs/2', FakeReply(200, jobJson(id: 2, title: _longTitle)))
        ..on('POST /applications/cv-check', FakeReply(200, cvCheckJson(long: true)));
      final app = TestApp(handler: routes.handle);
      await app.pump(tester);
      await app.signInDirectly(tester);
      for (final tab in ['İlanlar', 'Profil', 'Başvurularım']) {
        await tap(tester, find.descendant(of: find.byType(NavigationBar), matching: find.text(tab)));
      }
      await tap(tester, find.text('Java Geliştirici'));
      await scrollToEnd(tester);
      await tap(tester, find.byTooltip('Geri'));

      // Başvurulmamış ilan ve CV kontrolü raporu (uzun şart ve öneri metinleriyle)
      await tap(tester, find.descendant(of: find.byType(NavigationBar), matching: find.text('İlanlar')));
      await tap(tester, find.text(_longTitle));
      app.nextPdf = const PdfFile(
        name: 'ayse-kara-ozgecmis-2026-aralik-son-surum-guncel.pdf',
        bytes: [37, 80, 68, 70],
      );
      final check = find.widgetWithText(OutlinedButton, 'Önce CV’mi kontrol et');
      await tester.ensureVisible(check);
      await tester.pumpAndSettle();
      await tester.tap(check);
      // Rapor yüklenirken dönen gösterge var: kareler elle ilerletilir
      for (var i = 0; i < 10; i++) {
        await tester.pump(const Duration(milliseconds: 100));
      }
      // Her bölüm adım adım görünür alana getirilir: hepsi 320 px'te çizilip ölçülür
      for (final section in [
        'Genel tablo',
        'İlanın şartları',
        'ATS uygunluğu',
        'Biçim kontrolleri',
        'İçerik sorunları',
        'Yapılacaklar',
        'Mülakatta sorulabilecekler',
      ]) {
        await tester.scrollUntilVisible(find.text(section), 200, scrollable: find.byType(Scrollable).first);
        await tester.pumpAndSettle();
        expect(find.text(section), findsOneWidget);
      }
      await scrollToEnd(tester);
      expect(find.widgetWithText(FilledButton, 'Bu CV ile başvur'), findsOneWidget);
      await app.dispose(tester);
    });

    testWidgets('İK ekranları 320 px genişlikte taşmaz (yazı ölçeği $textScale)', (tester) async {
      narrowScreen(tester, textScale);
      final routes = Routes()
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
      final app = TestApp(handler: routes.handle);
      await app.pump(tester);
      await app.signInDirectly(tester, role: 'RECRUITER');
      await tap(tester, find.text('Java Geliştirici'));
      await scrollToEnd(tester);
      await tap(tester, find.text('Ayşe Kara'));
      await scrollToEnd(tester);
      await app.dispose(tester);
    });

    testWidgets('İK ilan formu 320 px genişlikte taşmaz (yazı ölçeği $textScale)', (tester) async {
      narrowScreen(tester, textScale);
      final job = jobJson(
        title: _longTitle,
        skills: ['Apache Kafka', 'Kubernetes', 'Dağıtık sistemler ve veri hatları', 'PostgreSQL'],
      );
      final routes = Routes()
        ..on(
          'GET /jobs/mine',
          FakeReply(
            200,
            pageJson([
              {...recruiterJobJson(), 'job': job},
            ]),
          ),
        )
        ..on('GET /jobs/1', FakeReply(200, {...job, 'description': 'Uzun ilan metni. ' * 60}))
        ..on('GET /jobs/1/stats', FakeReply(200, statsJson()))
        ..on('GET /applications', FakeReply(200, pageJson([])));
      final app = TestApp(handler: routes.handle);
      await app.pump(tester);
      await app.signInDirectly(tester, role: 'RECRUITER');

      // Yeni ilan: boş gönderim her alanın altına hata yazar
      await tap(tester, find.text('Yeni ilan'));
      await tester.enterText(find.widgetWithText(TextField, 'En az deneyim (yıl)'), '');
      await tap(tester, find.text('İlanı yayınla'));
      await scrollToEnd(tester);
      await tap(tester, find.byTooltip('Geri'));
      await tap(tester, find.text('Çık'));

      // İlan bilgileri ve düzenleme formu (uzun başlık, uzun yetkinlikler)
      await tap(tester, find.text(_longTitle));
      await scrollToEnd(tester);
      await tap(tester, find.text('Devamını göster'));
      await scrollToEnd(tester);
      await tap(tester, find.text('İlanı düzenle'));
      await scrollToEnd(tester);
      await app.dispose(tester);
    });
  }
}
