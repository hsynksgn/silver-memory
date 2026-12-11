import 'dart:convert';

/// Akıştan çözülen tek bir SSE mesajı.
class SseMessage {
  const SseMessage({required this.event, required this.data});

  /// `event:` alanı; yoksa boş.
  final String event;

  /// `data:` satırları (birden fazlaysa satır sonuyla birleştirilir).
  final String data;
}

/// Server-Sent Events metin biçimini parça parça ayrıştırır (WHATWG HTML, "event stream" bölümü).
///
/// Ağdan gelen baytlar satır ortasında, hatta çok baytlı bir UTF-8 karakterin ortasında bölünebilir;
/// bu yüzden çözümleyici ve yarım satır bir sonraki parçaya taşınır.
class SseParser {
  SseParser() {
    _bytes = const Utf8Decoder(allowMalformed: true).startChunkedConversion(_BufferSink(_decoded));
  }

  final _decoded = StringBuffer();
  late final ByteConversionSink _bytes;
  final _pending = StringBuffer();
  String _event = '';
  final List<String> _data = [];
  bool _lastWasCarriageReturn = false;

  /// Bir bayt parçasını işler, tamamlanan mesajları döner (boş satır mesajı bitirir).
  List<SseMessage> add(List<int> bytes) {
    _bytes.add(bytes);
    final text = _decoded.toString();
    _decoded.clear();
    return addText(text);
  }

  /// Metin parçasını işler (testler ve önceden çözülmüş metin için).
  List<SseMessage> addText(String text) {
    final messages = <SseMessage>[];
    for (var i = 0; i < text.length; i++) {
      final char = text[i];
      if (char == '\n' && _lastWasCarriageReturn) {
        // "\r\n": satır "\r" ile zaten bitti
        _lastWasCarriageReturn = false;
        continue;
      }
      _lastWasCarriageReturn = char == '\r';
      if (char == '\n' || char == '\r') {
        final message = _processLine(_pending.toString());
        _pending.clear();
        if (message != null) messages.add(message);
      } else {
        _pending.write(char);
      }
    }
    return messages;
  }

  SseMessage? _processLine(String line) {
    if (line.isEmpty) {
      // Boş satır: biriken alanlarla mesajı yayınla. Verisiz mesaj (yalnızca event) yayınlanmaz.
      if (_data.isEmpty) {
        _event = '';
        return null;
      }
      final message = SseMessage(event: _event, data: _data.join('\n'));
      _event = '';
      _data.clear();
      return message;
    }
    // ":" ile başlayan satır yorumdur (backend kalp atışı); yalnızca bağlantının canlı olduğunu gösterir
    if (line.startsWith(':')) return null;
    final colon = line.indexOf(':');
    final field = colon == -1 ? line : line.substring(0, colon);
    var value = colon == -1 ? '' : line.substring(colon + 1);
    if (value.startsWith(' ')) value = value.substring(1);
    switch (field) {
      case 'event':
        _event = value;
      case 'data':
        _data.add(value);
    }
    // id ve retry alanları kullanılmaz: yeniden bağlanırken yeni bilet alınır, kaçan veri REST'ten tazelenir
    return null;
  }
}

/// Çözümleyicinin ürettiği metni biriktirir; tamamlanmamış UTF-8 baytları çözümleyicide bekler.
class _BufferSink implements Sink<String> {
  _BufferSink(this._buffer);

  final StringBuffer _buffer;

  @override
  void add(String data) => _buffer.write(data);

  @override
  void close() {}
}
