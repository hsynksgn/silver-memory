import 'package:ai_hire_mobile/core/session/session_controller.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../support/fakes.dart';

/// Etiketiyle metin alanı bulur.
Finder field(String label) => find.widgetWithText(TextField, label);

void main() {
  // Kayıt formu ekrandan uzun: dokunmadan önce öğe görünür alana kaydırılır (kullanıcı da kaydırır)
  Future<void> tapVisible(WidgetTester tester, Finder finder) async {
    await tester.ensureVisible(finder);
    await tester.pumpAndSettle();
    await tester.tap(finder);
  }

  testWidgets('boş giriş formu gönderilmez, alan hataları gösterilir', (tester) async {
    final app = TestApp();
    await app.pump(tester);

    await tester.tap(find.widgetWithText(FilledButton, 'Giriş yap'));
    await tester.pump();

    expect(find.text('E-posta boş olamaz'), findsOneWidget);
    expect(find.text('Şifre boş olamaz'), findsOneWidget);
    expect(app.adapter.requests, isEmpty);
    await app.dispose(tester);
  });

  testWidgets('başarılı giriş adayı kendi ana ekranına götürür', (tester) async {
    final app = TestApp(
      handler: (request) => request.path == '/auth/login' ? FakeReply(200, authJson()) : null,
    );
    await app.pump(tester);

    await tester.enterText(field('E-posta'), ' ayse@example.com ');
    await tester.enterText(field('Şifre'), 'Sifre1234');
    await tester.tap(find.widgetWithText(FilledButton, 'Giriş yap'));
    await tester.pumpAndSettle();

    expect(find.byType(NavigationBar), findsOneWidget);
    expect(find.text('Sana özel ilanlar'), findsOneWidget);
    // E-posta kırpılarak gönderilir
    expect((app.adapter.requests.first.data as Map)['email'], 'ayse@example.com');
    await app.dispose(tester);
  });

  testWidgets('İK uzmanı İK ana ekranına gider', (tester) async {
    final app = TestApp(
      handler: (request) => FakeReply(200, authJson(role: 'RECRUITER', fullName: 'Deniz Yıldız')),
    );
    await app.pump(tester);

    await tester.enterText(field('E-posta'), 'deniz@example.com');
    await tester.enterText(field('Şifre'), 'Sifre1234');
    await tester.tap(find.widgetWithText(FilledButton, 'Giriş yap'));
    await tester.pumpAndSettle();

    expect(find.text('İlanların'), findsOneWidget);
    await app.dispose(tester);
  });

  testWidgets('hatalı şifre formun üstünde backend mesajıyla gösterilir', (tester) async {
    final app = TestApp(
      handler: (_) => FakeReply(401, errorBody(401, 'INVALID_CREDENTIALS', 'E-posta veya şifre hatalı.')),
    );
    await app.pump(tester);

    await tester.enterText(field('E-posta'), 'ayse@example.com');
    await tester.enterText(field('Şifre'), 'yanlis1');
    await tester.tap(find.widgetWithText(FilledButton, 'Giriş yap'));
    await tester.pumpAndSettle();

    expect(find.text('E-posta veya şifre hatalı.'), findsOneWidget);
    expect(app.session.status, AuthStatus.signedOut);
    await app.dispose(tester);
  });

  testWidgets('oturum süresi dolunca giriş ekranı nedenini söyler', (tester) async {
    final app = TestApp(handler: (request) => FakeReply(200, authJson()));
    await app.pump(tester);
    await app.signInDirectly(tester);
    expect(find.text('Sana özel ilanlar'), findsOneWidget);

    // Sunucu bir istekte 401 döner: API istemcisi oturumu kapattırır
    app.adapter.handler = (_) => FakeReply(401, errorBody(401, 'UNAUTHORIZED', 'Oturum geçersiz.'));
    // Gerçek dio isteği sahte zaman dışında çalıştırılır
    await tester.runAsync(() => app.api.me().then<void>((_) {}, onError: (_) {}));
    await tester.pumpAndSettle();

    expect(find.text('Giriş yap'), findsWidgets);
    expect(find.text('Oturumunun süresi doldu. Devam etmek için tekrar giriş yap.'), findsOneWidget);
    await app.dispose(tester);
  });

  testWidgets('kayıt: KVKK onayı zorunlu; İK seçilince yetenek havuzu sorulmaz', (tester) async {
    final app = TestApp();
    await app.pump(tester);
    await tapVisible(tester, find.widgetWithText(TextButton, 'Kayıt ol', skipOffstage: false));
    await tester.pumpAndSettle();

    expect(find.textContaining('Yetenek havuzuna katılmak', skipOffstage: false), findsOneWidget);
    await tapVisible(tester, find.text('İşe alım yapıyorum'));
    await tester.pumpAndSettle();
    expect(find.textContaining('Yetenek havuzuna katılmak', skipOffstage: false), findsNothing);

    await tester.enterText(field('Ad soyad'), 'Deniz Yıldız');
    await tester.enterText(field('E-posta'), 'deniz@example.com');
    await tester.enterText(field('Şifre'), 'sadeceharf');
    await tapVisible(tester, find.widgetWithText(FilledButton, 'Hesap oluştur', skipOffstage: false));
    await tester.pump();

    expect(
      find.text('Kayıt olmak için aydınlatma metnini onaylamalısın', skipOffstage: false),
      findsOneWidget,
    );
    expect(find.text('Şifre en az bir harf ve bir rakam içermelidir'), findsOneWidget);
    expect(app.adapter.requests, isEmpty);
    await app.dispose(tester);
  });

  testWidgets('başarılı kayıt rızaları gönderir, kayıt sayfasını kapatıp ana ekranı açar', (tester) async {
    final app = TestApp(handler: (request) => FakeReply(201, authJson()));
    await app.pump(tester);
    await tapVisible(tester, find.widgetWithText(TextButton, 'Kayıt ol', skipOffstage: false));
    await tester.pumpAndSettle();

    await tester.enterText(field('Ad soyad'), 'Ayşe Kara');
    await tester.enterText(field('E-posta'), 'ayse@example.com');
    await tester.enterText(field('Şifre'), 'Sifre1234');
    await tapVisible(tester, find.textContaining('Aydınlatma metnini okudum', skipOffstage: false));
    await tapVisible(tester, find.textContaining('Yetenek havuzuna katılmak', skipOffstage: false));
    await tapVisible(tester, find.widgetWithText(FilledButton, 'Hesap oluştur', skipOffstage: false));
    await tester.pumpAndSettle();

    // Aday ana ekranı açılınca kendi listelerini de ister; kayıt isteği ayrıca bulunur
    final body = app.adapter.requests.singleWhere((r) => r.path == '/auth/register').data as Map;
    expect(body['kvkkConsent'], isTrue);
    expect(body['talentPoolConsent'], isTrue);
    expect(body['role'], 'CANDIDATE');
    expect(find.text('Hesap oluştur'), findsNothing);
    expect(find.byType(NavigationBar), findsOneWidget);
    await app.dispose(tester);
  });

  testWidgets('backend alan hatası ilgili alanın altında gösterilir', (tester) async {
    final app = TestApp(
      handler: (_) => FakeReply(
        409,
        errorBody(409, 'EMAIL_ALREADY_EXISTS', 'Bu e-posta ile kayıtlı bir hesap var.', [
          {'field': 'email', 'message': 'Bu e-posta ile kayıtlı bir hesap var.'},
        ]),
      ),
    );
    await app.pump(tester);
    await tapVisible(tester, find.widgetWithText(TextButton, 'Kayıt ol', skipOffstage: false));
    await tester.pumpAndSettle();

    await tester.enterText(field('Ad soyad'), 'Ayşe Kara');
    await tester.enterText(field('E-posta'), 'ayse@example.com');
    await tester.enterText(field('Şifre'), 'Sifre1234');
    await tapVisible(tester, find.textContaining('Aydınlatma metnini okudum', skipOffstage: false));
    await tapVisible(tester, find.widgetWithText(FilledButton, 'Hesap oluştur', skipOffstage: false));
    await tester.pumpAndSettle();

    // Mesaj alanın altında bir kez görünür; formun üstünde tekrarlanmaz
    expect(find.text('Bu e-posta ile kayıtlı bir hesap var.'), findsOneWidget);
    await app.dispose(tester);
  });

  testWidgets('çıkış menüsü oturumu kapatır', (tester) async {
    final app = TestApp(handler: (request) => FakeReply(200, authJson()));
    await app.pump(tester);
    await app.signInDirectly(tester);

    await tester.tap(find.byTooltip('Hesap'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Çıkış yap'));
    await tester.pumpAndSettle();

    expect(app.session.status, AuthStatus.signedOut);
    expect(find.text('Kaldığın yerden devam et.'), findsOneWidget);
    // Kullanıcının kendi çıkışında "süren doldu" uyarısı gösterilmez
    expect(find.textContaining('süresi doldu'), findsNothing);
    await app.dispose(tester);
  });
}
