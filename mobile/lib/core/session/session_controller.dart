import 'dart:async';

import 'package:flutter/foundation.dart';

import '../models/user.dart';
import 'session.dart';

/// Oturumun durumu: açılışta saklı oturum okunurken [loading].
enum AuthStatus { loading, signedOut, signedIn }

/// Oturumun neden kapandığı: giriş ekranı "süren doldu" uyarısını yalnızca [expired] için gösterir.
enum SignOutReason { user, expired }

/// Oturumun tek sahibi. Ekranlar durumu buradan dinler; API istemcisi token'ı buradan alır.
///
/// Token'ın süresi dolunca (24 saat) zamanlayıcıyla, sunucu 401 döndüğünde de API istemcisinin bildirimiyle
/// oturum kapatılır (spesifikasyon Bölüm 9: "401 alındığında oturum kapatılır").
class SessionController extends ChangeNotifier {
  SessionController(this._store, {DateTime Function()? now}) : _now = now ?? DateTime.now;

  final SessionStore _store;
  final DateTime Function() _now;

  AuthStatus _status = AuthStatus.loading;
  Session? _session;
  SignOutReason? _lastSignOutReason;
  Timer? _expiryTimer;

  AuthStatus get status => _status;
  Session? get session => _session;
  User? get user => _session?.user;
  SignOutReason? get lastSignOutReason => _lastSignOutReason;

  /// İsteklere eklenecek token. Süresi geçmişse null döner ve oturum kapatılır.
  String? get token {
    final session = _session;
    if (session == null) return null;
    if (session.isExpiredAt(_now())) {
      // Getter içinden bildirim yapılmaz; kapatma bir sonraki mikro görevde çalışır
      scheduleMicrotask(() => signOut(SignOutReason.expired));
      return null;
    }
    return session.token;
  }

  /// Açılışta saklı oturumu yükler.
  Future<void> restore() async {
    final session = await _store.load(_now());
    if (session == null) {
      _setSignedOut(null);
    } else {
      _setSignedIn(session);
    }
  }

  /// Giriş veya kayıt yanıtıyla oturumu açar ve cihaza kaydeder.
  Future<void> signIn(AuthResponse response) async {
    final session = Session.fromAuth(response);
    await _store.save(session);
    _lastSignOutReason = null;
    _setSignedIn(session);
  }

  /// Profil değişince (ör. CV yüklendi) token'a dokunmadan kullanıcıyı günceller.
  Future<void> updateUser(User user) async {
    final session = _session;
    if (session == null) return;
    final updated = session.copyWith(user: user);
    await _store.save(updated);
    _session = updated;
    notifyListeners();
  }

  /// Oturumu kapatır. Zaten kapalıysa bir şey yapmaz (art arda gelen 401'ler tek çıkış üretir).
  Future<void> signOut([SignOutReason reason = SignOutReason.user]) async {
    if (_status == AuthStatus.signedOut) return;
    await _store.clear();
    _setSignedOut(reason);
  }

  void _setSignedIn(Session session) {
    _session = session;
    _status = AuthStatus.signedIn;
    _expiryTimer?.cancel();
    final remaining = session.expiresAt.difference(_now());
    _expiryTimer = Timer(
      remaining.isNegative ? Duration.zero : remaining,
      () => signOut(SignOutReason.expired),
    );
    notifyListeners();
  }

  void _setSignedOut(SignOutReason? reason) {
    _expiryTimer?.cancel();
    _expiryTimer = null;
    _session = null;
    _status = AuthStatus.signedOut;
    _lastSignOutReason = reason;
    notifyListeners();
  }

  @override
  void dispose() {
    _expiryTimer?.cancel();
    super.dispose();
  }
}
