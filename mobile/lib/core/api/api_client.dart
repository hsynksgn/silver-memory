import 'package:dio/dio.dart';

import '../models/user.dart';
import 'api_exception.dart';

/// Backend REST istemcisi (dio).
///
/// - Her isteğe o anki JWT eklenir (token her seferinde [tokenProvider]'dan okunur: çıkıştan sonra eski token
///   gönderilmez).
/// - Kimlik uçları dışındaki her 401 oturumun geçersiz olduğunu gösterir: [onUnauthorized] çağrılır ve
///   uygulama oturumu kapatır. Giriş/kayıttaki 401 "şifre hatalı" demektir, formda gösterilir.
/// - Dio hataları ekranlara [ApiException] olarak ulaşır.
class ApiClient {
  ApiClient({required String baseUrl, required this.tokenProvider, this.onUnauthorized, Dio? dio})
    : dio =
          dio ??
          Dio(
            BaseOptions(
              baseUrl: baseUrl,
              connectTimeout: const Duration(seconds: 10),
              receiveTimeout: const Duration(seconds: 60),
            ),
          ) {
    this.dio.interceptors.add(
      InterceptorsWrapper(
        onRequest: (options, handler) {
          final token = tokenProvider();
          if (token != null) options.headers['Authorization'] = 'Bearer $token';
          handler.next(options);
        },
        onError: (error, handler) {
          if (error.response?.statusCode == 401 && !error.requestOptions.path.startsWith('/auth/')) {
            onUnauthorized?.call();
          }
          handler.next(error);
        },
      ),
    );
  }

  final Dio dio;
  final String? Function() tokenProvider;
  void Function()? onUnauthorized;

  /// İsteği çalıştırır, hatayı [ApiException]'a çevirir.
  Future<T> send<T>(
    Future<Response<dynamic>> Function(Dio dio) request,
    T Function(dynamic data) parse,
  ) async {
    try {
      final response = await request(dio);
      return parse(response.data);
    } catch (error) {
      throw ApiException.from(error);
    }
  }

  Future<AuthResponse> login(String email, String password) => send(
    (dio) => dio.post('/auth/login', data: {'email': email.trim(), 'password': password}),
    (data) => AuthResponse.fromJson(data as Map<String, dynamic>),
  );

  Future<AuthResponse> register(RegisterRequest request) => send(
    (dio) => dio.post('/auth/register', data: request.toJson()),
    (data) => AuthResponse.fromJson(data as Map<String, dynamic>),
  );

  Future<User> me() =>
      send((dio) => dio.get('/users/me'), (data) => User.fromJson(data as Map<String, dynamic>));

  /// SSE aboneliği için tek kullanımlık bilet (JWT URL'ye konmaz; spesifikasyon Bölüm 6.7).
  Future<String> sseTicket() =>
      send((dio) => dio.post('/sse/ticket'), (data) => (data as Map<String, dynamic>)['ticket'] as String);
}
