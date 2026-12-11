import 'package:dio/dio.dart';

/// Bir bağlantı denemesini iptal etmek için işaret (sessizlik zaman aşımı veya çıkış).
class SseCancel {
  bool _cancelled = false;
  final List<void Function()> _listeners = [];

  bool get isCancelled => _cancelled;

  /// İptalde çağrılır; zaten iptal edildiyse hemen çağrılır.
  void onCancel(void Function() listener) {
    if (_cancelled) {
      listener();
    } else {
      _listeners.add(listener);
    }
  }

  void cancel() {
    if (_cancelled) return;
    _cancelled = true;
    for (final listener in List.of(_listeners)) {
      listener();
    }
    _listeners.clear();
  }
}

/// Açılan akışın durum kodu, içerik türü ve gövde baytları.
class SseResponse {
  const SseResponse({required this.statusCode, required this.contentType, required this.body});

  final int statusCode;
  final String contentType;
  final Stream<List<int>> body;
}

/// Akışı açan katman. Android'de dio (spesifikasyon: `ResponseType.stream`); Chrome önizlemesinde tarayıcı
/// `fetch`'i kullanılır, çünkü dio'nun web adaptörü yanıtı ancak bittiğinde verir (SSE hiç bitmez).
abstract interface class SseTransport {
  Future<SseResponse> open(String url, SseCancel cancel);
}

/// dio ile akış: yanıt gövdesi geldikçe parça parça okunur.
class DioSseTransport implements SseTransport {
  DioSseTransport(this._dio);

  final Dio _dio;

  @override
  Future<SseResponse> open(String url, SseCancel cancel) async {
    final cancelToken = CancelToken();
    cancel.onCancel(() => cancelToken.cancel('SSE bağlantısı kapatıldı'));
    final response = await _dio.get<ResponseBody>(
      url,
      cancelToken: cancelToken,
      options: Options(
        responseType: ResponseType.stream,
        headers: {'Accept': 'text/event-stream'},
        // Akış uzun süre veri getirmeyebilir; sessizlik kontrolünü bağlantı döngüsü yapar
        receiveTimeout: Duration.zero,
        // Hata durumlarını döngü kendisi değerlendirir (401 bilet geçersiz, 5xx yeniden dene)
        validateStatus: (_) => true,
      ),
    );
    final body = response.data;
    return SseResponse(
      statusCode: response.statusCode ?? 0,
      contentType: response.headers.value(Headers.contentTypeHeader) ?? '',
      body: body == null ? const Stream.empty() : body.stream,
    );
  }
}
