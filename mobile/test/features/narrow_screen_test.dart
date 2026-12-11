import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';

import '../support/candidate_fixtures.dart';
import '../support/fakes.dart';

/// Dar ekran (320 px, küçük Android telefon) ve büyük yazı ayarı (%130) için taşma testi. Flutter testlerinin
/// varsayılan yazı tipi her harfi kare çizer ve genişliği abartır; gerçek ölçü için gömülü yazı tipleri yüklenir.
/// Taşma (RenderFlex overflow) testi başarısız sayar.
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
        ..on('GET /jobs', FakeReply(200, pageJson([jobJson()])));
      final app = TestApp(handler: routes.handle);
      await app.pump(tester);
      await app.signInDirectly(tester);
      for (final tab in ['İlanlar', 'Profil', 'Başvurularım']) {
        await tap(tester, find.descendant(of: find.byType(NavigationBar), matching: find.text(tab)));
      }
      await tap(tester, find.text('Java Geliştirici'));
      await scrollToEnd(tester);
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
  }
}
