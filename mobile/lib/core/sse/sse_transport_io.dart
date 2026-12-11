import 'package:dio/dio.dart';

import 'sse_transport.dart';

/// Android ve masaüstünde dio akışı kullanılır.
SseTransport createPlatformSseTransport(Dio dio) => DioSseTransport(dio);
