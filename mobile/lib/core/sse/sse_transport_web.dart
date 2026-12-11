import 'dart:async';
import 'dart:js_interop';

import 'package:dio/dio.dart';
import 'package:web/web.dart' as web;

import 'sse_transport.dart';

/// Tarayıcıda (Chrome önizlemesi) akış `fetch` + `ReadableStream` ile okunur: dio'nun web adaptörü
/// XMLHttpRequest yanıtını ancak tamamlanınca verdiği için SSE olaylarını hiç iletmezdi.
SseTransport createPlatformSseTransport(Dio dio) => _FetchSseTransport();

class _FetchSseTransport implements SseTransport {
  @override
  Future<SseResponse> open(String url, SseCancel cancel) async {
    final controller = web.AbortController();
    cancel.onCancel(() => controller.abort());
    final headers = web.Headers()..append('Accept', 'text/event-stream');
    final response = await web.window
        .fetch(url.toJS, web.RequestInit(headers: headers, signal: controller.signal))
        .toDart;
    return SseResponse(
      statusCode: response.status,
      contentType: response.headers.get('content-type') ?? '',
      body: _read(response, cancel),
    );
  }

  Stream<List<int>> _read(web.Response response, SseCancel cancel) async* {
    final stream = response.body;
    if (stream == null) return;
    final reader = stream.getReader() as web.ReadableStreamDefaultReader;
    try {
      while (!cancel.isCancelled) {
        final result = await reader.read().toDart;
        if (result.done) break;
        final chunk = result.value;
        if (chunk != null) yield (chunk as JSUint8Array).toDart;
      }
    } catch (_) {
      // Bilerek iptal edildiyse (çıkış, sessizlik zaman aşımı) bekleyen okuma AbortError ile reddedilir;
      // bu bir hata değildir. Diğer hatalar bağlantı döngüsüne iletilir, o da yeniden bağlanır.
      if (!cancel.isCancelled) rethrow;
    } finally {
      try {
        reader.releaseLock();
      } catch (_) {
        // İptal edilmiş akışta kilit zaten bırakılmış olabilir
      }
    }
  }
}
