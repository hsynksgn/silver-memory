/// Derleme anında `--dart-define` ile verilen uygulama ayarları.
///
/// Gizli değer içermez; yalnızca backend adresi. Örnek:
/// `flutter run --dart-define=API_BASE_URL=http://10.0.2.2:8080`
class AppConfig {
  const AppConfig._();

  /// Backend'in kök adresi (sonuna `/api` eklenir). Varsayılan, Android emülatöründen bilgisayardaki
  /// backend'e ulaşan özel adrestir (emülatörde `localhost` telefonun kendisidir).
  static const String apiBaseUrl = String.fromEnvironment(
    'API_BASE_URL',
    defaultValue: 'http://10.0.2.2:8080',
  );

  /// REST uçlarının taban adresi: kök adres + `/api` (sondaki eğik çizgiler tekrarlanmasın diye temizlenir).
  static String get apiRoot => apiRootFor(apiBaseUrl);

  /// [baseUrl] için `/api` taban adresini üretir (testlerde farklı adreslerle denenir).
  static String apiRootFor(String baseUrl) => '${baseUrl.replaceAll(RegExp(r'/+$'), '')}/api';
}
