import 'package:ai_hire_mobile/core/api/api_client.dart';
import 'package:ai_hire_mobile/core/api/api_exception.dart';
import 'package:ai_hire_mobile/core/config.dart';
import 'package:ai_hire_mobile/core/models/user.dart';
import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';

import '../support/fakes.dart';

void main() {
  late FakeAdapter adapter;
  late ApiClient api;
  String? token;
  late int unauthorizedCalls;

  setUp(() {
    token = 'abc';
    unauthorizedCalls = 0;
    adapter = FakeAdapter((_) => const FakeReply(200, {}));
    api = ApiClient(
      baseUrl: 'http://test/api',
      tokenProvider: () => token,
      onUnauthorized: () => unauthorizedCalls++,
      dio: Dio(BaseOptions(baseUrl: 'http://test/api')),
    );
    api.dio.httpClientAdapter = adapter;
  });

  test('API_BASE_URL sonuna /api ekler, sondaki eğik çizgiyi tekrarlamaz', () {
    expect(AppConfig.apiRootFor('http://10.0.2.2:8080'), 'http://10.0.2.2:8080/api');
    expect(AppConfig.apiRootFor('https://ornek.com/'), 'https://ornek.com/api');
  });

  test('her isteğe o anki token eklenir; çıkıştan sonra eklenmez', () async {
    adapter.handler = (_) => FakeReply(200, userJson());
    await api.me();
    token = null;
    await api.me();

    expect(adapter.requests[0].headers['Authorization'], 'Bearer abc');
    expect(adapter.requests[1].headers.containsKey('Authorization'), isFalse);
  });

  test('kimlik uçları dışındaki 401 oturumu kapattırır', () async {
    adapter.handler = (_) => FakeReply(401, errorBody(401, 'UNAUTHORIZED', 'Oturum geçersiz.'));

    await expectLater(api.me(), throwsA(isA<ApiException>().having((e) => e.status, 'status', 401)));
    expect(unauthorizedCalls, 1);
  });

  test('girişteki 401 "şifre hatalı" demektir: oturum kapatılmaz, mesaj formda gösterilir', () async {
    adapter.handler = (_) =>
        FakeReply(401, errorBody(401, 'INVALID_CREDENTIALS', 'E-posta veya şifre hatalı.'));

    await expectLater(
      api.login('a@b.co', 'x'),
      throwsA(isA<ApiException>().having((e) => e.message, 'message', 'E-posta veya şifre hatalı.')),
    );
    expect(unauthorizedCalls, 0);
  });

  test('alan hatalarını alan adına göre eşler; formda alanı olmayan hata genel mesaja düşer', () async {
    adapter.handler = (_) => FakeReply(
      400,
      errorBody(400, 'VALIDATION_FAILED', 'Doğrulama hatası', [
        {'field': 'email', 'message': 'Bu e-posta zaten kayıtlı'},
        {'field': 'email', 'message': 'İkinci mesaj'},
      ]),
    );

    try {
      await api.me();
      fail('hata bekleniyordu');
    } on ApiException catch (error) {
      expect(error.code, 'VALIDATION_FAILED');
      expect(error.fieldErrorMap, {'email': 'Bu e-posta zaten kayıtlı'});
      expect(error.formMessage(['email']), isNull);
      expect(error.formMessage(['password']), 'Doğrulama hatası');
    }
  });

  test('sunucuya ulaşılamazsa ağ mesajı, proxy 502 sayfasında sunucu mesajı verir', () async {
    adapter.handler = (_) => null;
    await expectLater(
      api.me(),
      throwsA(isA<ApiException>().having((e) => e.message, 'm', networkErrorMessage)),
    );

    adapter.handler = (_) => const FakeReply(502, '<html>Bad Gateway</html>');
    await expectLater(
      api.me(),
      throwsA(isA<ApiException>().having((e) => e.message, 'm', serverUnavailableMessage)),
    );
  });

  test('kayıt isteği backend alan adlarıyla gider; İK için havuz rızası false gönderilir', () async {
    adapter.handler = (_) => FakeReply(201, authJson(role: 'RECRUITER'));
    await api.register(
      const RegisterRequest(
        fullName: ' İK Uzmanı ',
        email: ' ik@example.com ',
        password: 'Sifre1234',
        role: UserRole.recruiter,
        kvkkConsent: true,
        // İK formunda bu kutu görünmez; yine de işaretli kalsa bile gönderilmez
        talentPoolConsent: true,
      ),
    );

    final body = adapter.requests.single.data as Map<String, dynamic>;
    expect(body['role'], 'RECRUITER');
    expect(body['talentPoolConsent'], isFalse);
    expect(body.containsKey('title'), isFalse);
    expect(body['email'], 'ik@example.com');
    expect(body['fullName'], 'İK Uzmanı');
  });
}
