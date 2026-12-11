import 'dart:convert';

import 'package:ai_hire_mobile/core/sse/sse_parser.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  group('SseParser', () {
    test('olay adı ve veriyi boş satırda yayınlar', () {
      final parser = SseParser();
      final messages = parser.addText('event: APPLICATION_ANALYZED\ndata: {"applicationId":3}\n\n');

      expect(messages, hasLength(1));
      expect(messages.single.event, 'APPLICATION_ANALYZED');
      expect(messages.single.data, '{"applicationId":3}');
    });

    test('satır ortasında bölünen parçaları birleştirir', () {
      final parser = SseParser();
      expect(parser.addText('event: BATCH_PRO'), isEmpty);
      expect(parser.addText('GRESS\ndata: {"comp'), isEmpty);
      final messages = parser.addText('leted":2}\n\n');

      expect(messages.single.event, 'BATCH_PROGRESS');
      expect(messages.single.data, '{"completed":2}');
    });

    test('CRLF satır sonlarını ve çok satırlı veriyi destekler', () {
      final parser = SseParser();
      final messages = parser.addText('event: X\r\ndata: a\r\ndata: b\r\n\r\n');

      expect(messages.single.data, 'a\nb');
    });

    test('yorum satırlarını (kalp atışı) ve verisiz olayları yayınlamaz', () {
      final parser = SseParser();
      expect(parser.addText(':keep-alive\n\nevent: X\n\n'), isEmpty);
      // Verisiz olayın adı sonraki mesaja taşınmaz
      expect(parser.addText('data: y\n\n').single.event, '');
    });

    test('baytların ortasından bölünen Türkçe karakterleri bozmaz', () {
      final parser = SseParser();
      final bytes = utf8.encode('data: {"jobTitle":"Geliştirici"}\n\n');
      // "ş" iki baytlık bir karakterdir; tam ortasından bölünür
      final split = bytes.indexOf(0xC5) + 1;
      expect(parser.add(bytes.sublist(0, split)), isEmpty);
      final messages = parser.add(bytes.sublist(split));

      expect(messages.single.data, '{"jobTitle":"Geliştirici"}');
    });
  });
}
