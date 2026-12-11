import 'package:flutter_secure_storage/flutter_secure_storage.dart';

/// Oturum bilgisinin saklandığı basit anahtar-değer deposu.
///
/// Uygulamada şifreli depolama ([SecureKeyValueStore]) kullanılır; testler bellek içi sürümle çalışır,
/// çünkü widget testlerinde platform kanalı (Android Keystore) yoktur.
abstract interface class KeyValueStore {
  Future<String?> read(String key);

  Future<void> write(String key, String value);

  Future<void> delete(String key);
}

/// `flutter_secure_storage` üzerinde depo: Android'de Keystore ile şifrelenir (spesifikasyon Bölüm 9).
/// JWT düz metin tercihlerde (SharedPreferences) tutulmaz; rootlu cihazda bile okunması zorlaşır.
class SecureKeyValueStore implements KeyValueStore {
  SecureKeyValueStore([FlutterSecureStorage? storage]) : _storage = storage ?? const FlutterSecureStorage();

  final FlutterSecureStorage _storage;

  @override
  Future<String?> read(String key) => _storage.read(key: key);

  @override
  Future<void> write(String key, String value) => _storage.write(key: key, value: value);

  @override
  Future<void> delete(String key) => _storage.delete(key: key);
}

/// Bellek içi depo: testler ve depolamanın açılamadığı durumlar için.
class MemoryKeyValueStore implements KeyValueStore {
  final Map<String, String> values = {};

  @override
  Future<String?> read(String key) async => values[key];

  @override
  Future<void> write(String key, String value) async => values[key] = value;

  @override
  Future<void> delete(String key) async => values.remove(key);
}
