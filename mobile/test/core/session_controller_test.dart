import 'dart:convert';

import 'package:ai_hire_mobile/core/models/user.dart';
import 'package:ai_hire_mobile/core/session/key_value_store.dart';
import 'package:ai_hire_mobile/core/session/session.dart';
import 'package:ai_hire_mobile/core/session/session_controller.dart';
import 'package:fake_async/fake_async.dart';
import 'package:flutter_test/flutter_test.dart';

import '../support/fakes.dart';

void main() {
  late MemoryKeyValueStore store;
  late SessionController controller;

  setUp(() {
    store = MemoryKeyValueStore();
    controller = SessionController(SessionStore(store));
  });

  tearDown(() => controller.dispose());

  AuthResponse auth({Duration validFor = const Duration(hours: 24), String role = 'CANDIDATE'}) {
    final json = authJson(role: role);
    json['expiresAt'] = DateTime.now().toUtc().add(validFor).toIso8601String();
    return AuthResponse.fromJson(json);
  }

  test('saklı oturum yoksa çıkış durumunda açılır', () async {
    await controller.restore();
    expect(controller.status, AuthStatus.signedOut);
    expect(controller.lastSignOutReason, isNull);
  });

  test('giriş oturumu kaydeder; uygulama yeniden açılınca aynı oturum yüklenir', () async {
    await controller.signIn(auth(role: 'RECRUITER'));
    expect(controller.status, AuthStatus.signedIn);
    expect(controller.token, 'test-token');

    final reopened = SessionController(SessionStore(store));
    await reopened.restore();
    expect(reopened.user?.role, UserRole.recruiter);
    reopened.dispose();
  });

  test('süresi geçmiş veya bozuk saklı oturum silinir', () async {
    store.values[SessionStore.storageKey] = jsonEncode(
      Session.fromAuth(auth(validFor: const Duration(minutes: -1))).toJson(),
    );
    await controller.restore();
    expect(controller.status, AuthStatus.signedOut);
    expect(store.values, isEmpty);

    store.values[SessionStore.storageKey] = '{bozuk';
    await SessionController(SessionStore(store)).restore();
    expect(store.values, isEmpty);
  });

  test('çıkış depoyu temizler ve nedeni saklar; ikinci çıkış bir şey yapmaz', () async {
    await controller.signIn(auth());
    var notifications = 0;
    controller.addListener(() => notifications++);

    await controller.signOut(SignOutReason.expired);
    await controller.signOut();

    expect(store.values, isEmpty);
    expect(controller.lastSignOutReason, SignOutReason.expired);
    expect(notifications, 1);
  });

  test('token süresi dolunca oturum kendiliğinden kapanır', () {
    fakeAsync((async) {
      controller.signIn(auth(validFor: const Duration(hours: 1)));
      async.flushMicrotasks();
      expect(controller.status, AuthStatus.signedIn);

      async.elapse(const Duration(hours: 1, seconds: 1));
      expect(controller.status, AuthStatus.signedOut);
      expect(controller.lastSignOutReason, SignOutReason.expired);
    });
  });
}
