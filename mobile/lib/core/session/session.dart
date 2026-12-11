import 'dart:convert';

import '../models/user.dart';
import 'key_value_store.dart';

/// Oturum açmış kullanıcının token'ı, bitiş zamanı ve profili.
class Session {
  const Session({required this.token, required this.expiresAt, required this.user});

  factory Session.fromAuth(AuthResponse response) =>
      Session(token: response.token, expiresAt: response.expiresAt, user: response.user);

  final String token;
  final DateTime expiresAt;
  final User user;

  /// Süresi geçmiş token ile istek gönderilmez (gereksiz 401 ve kafa karıştırıcı hata yerine çıkış).
  bool isExpiredAt(DateTime now) => !expiresAt.isAfter(now);

  Session copyWith({User? user}) => Session(token: token, expiresAt: expiresAt, user: user ?? this.user);

  Map<String, dynamic> toJson() => {
    'token': token,
    'expiresAt': expiresAt.toUtc().toIso8601String(),
    'user': user.toJson(),
  };

  factory Session.fromJson(Map<String, dynamic> json) => Session(
    token: json['token'] as String,
    expiresAt: DateTime.parse(json['expiresAt'] as String),
    user: User.fromJson(json['user'] as Map<String, dynamic>),
  );
}

/// Oturumun cihazda saklanması. Uygulama kapanıp açılınca kullanıcı tekrar giriş yapmaz.
class SessionStore {
  SessionStore(this._store);

  static const storageKey = 'ai-hire.session';

  final KeyValueStore _store;

  /// Saklı oturumu döner; yoksa, bozuksa veya süresi geçmişse null döner ve kaydı siler.
  Future<Session?> load(DateTime now) async {
    final String? raw;
    try {
      raw = await _store.read(storageKey);
    } catch (_) {
      // Şifreli depo açılamadı (ör. Keystore anahtarı geçersiz): kullanıcı yeniden giriş yapar
      return null;
    }
    if (raw == null) return null;
    try {
      final session = Session.fromJson(jsonDecode(raw) as Map<String, dynamic>);
      if (session.token.isEmpty || session.isExpiredAt(now)) {
        await clear();
        return null;
      }
      return session;
    } catch (_) {
      await clear();
      return null;
    }
  }

  Future<void> save(Session session) => _store.write(storageKey, jsonEncode(session.toJson()));

  Future<void> clear() async {
    try {
      await _store.delete(storageKey);
    } catch (_) {
      // Silinemese bile bellekteki oturum kapatılır; bir sonraki açılışta süresi dolunca atılır
    }
  }
}
