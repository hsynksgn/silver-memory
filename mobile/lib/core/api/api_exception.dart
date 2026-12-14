import 'dart:convert';

import 'package:dio/dio.dart';

/// Ağ hatası veya yanıt alınamaması durumunda gösterilen mesaj.
const networkErrorMessage = 'Sunucuya ulaşılamadı. İnternet bağlantını kontrol edip tekrar dene.';

/// Backend'in önündeki proxy hata verdiğinde (gövdesi standart biçimde olmayan 5xx).
const serverUnavailableMessage = 'Sunucuya şu an ulaşılamıyor. Biraz sonra tekrar dene.';

const _unknownErrorMessage = 'Beklenmeyen bir hata oluştu. Lütfen tekrar dene.';

/// Bir form alanına bağlı doğrulama hatası (backend: `ErrorResponse.fieldErrors`).
class FieldError {
  const FieldError(this.field, this.message);

  final String field;
  final String message;
}

/// Uygulamanın tek hata türü: ekranlar Dio ayrıntısıyla değil, bununla çalışır.
///
/// Backend standart `ErrorResponse` gövdesi döndüyse onun Türkçe mesajı ve `code` alanı kullanılır;
/// istemci kararlarını mesaja değil koda göre verir (spesifikasyon Bölüm 8).
class ApiException implements Exception {
  const ApiException({required this.message, this.status, this.code, this.fieldErrors = const []});

  final String message;
  final int? status;
  final String? code;
  final List<FieldError> fieldErrors;

  /// Herhangi bir hatayı [ApiException]'a çevirir.
  factory ApiException.from(Object error) {
    if (error is ApiException) return error;
    if (error is! DioException) return const ApiException(message: _unknownErrorMessage);

    final response = error.response;
    if (response == null) {
      // Bağlantı kurulamadı, zaman aşımı vb.: sunucudan hiç yanıt yok
      return const ApiException(message: networkErrorMessage);
    }
    final data = _decodeBytes(response.data);
    if (data is Map && data['code'] is String && data['message'] is String) {
      final fieldErrors = (data['fieldErrors'] as List? ?? const [])
          .whereType<Map>()
          .map((item) => FieldError('${item['field']}', '${item['message']}'))
          .toList();
      return ApiException(
        message: data['message'] as String,
        status: response.statusCode,
        code: data['code'] as String,
        fieldErrors: fieldErrors,
      );
    }
    // Backend'in kendi 500'leri her zaman standart gövdeyle gelir; gövdesiz 5xx'i proxy üretmiştir
    final status = response.statusCode ?? 0;
    return ApiException(
      message: status >= 500 ? serverUnavailableMessage : _unknownErrorMessage,
      status: response.statusCode,
    );
  }

  /// Dosya indirme isteklerinde (`ResponseType.bytes`) hata gövdesi de bayt gelir; standart JSON gövdesi
  /// okunabilsin diye çözülür. JSON değilse (ör. proxy'nin HTML sayfası) olduğu gibi bırakılır.
  static Object? _decodeBytes(Object? data) {
    if (data is! List<int>) return data;
    try {
      return jsonDecode(utf8.decode(data));
    } on FormatException {
      return data;
    }
  }

  /// Alan adına göre ilk hata mesajı; formlar mesajı ilgili alanın altında gösterir.
  Map<String, String> get fieldErrorMap {
    final result = <String, String>{};
    for (final error in fieldErrors) {
      result.putIfAbsent(error.field, () => error.message);
    }
    return result;
  }

  /// Formun üstünde gösterilecek genel mesaj: hata formdaki bir alana bağlıysa null (alanın altında görünür),
  /// değilse (şifre hatalı, 409, 429, ağ hatası) mesajın kendisi. Kullanıcı hiçbir durumda mesajsız kalmaz.
  String? formMessage(Iterable<String> formFields) {
    final shownOnField = fieldErrorMap.keys.any((field) => formFields.contains(field));
    return shownOnField ? null : message;
  }

  @override
  String toString() => message;
}
