// Platforma göre SSE taşıyıcısı: tarayıcıda fetch, diğerlerinde (Android) dio.
export 'sse_transport_io.dart' if (dart.library.js_interop) 'sse_transport_web.dart';
