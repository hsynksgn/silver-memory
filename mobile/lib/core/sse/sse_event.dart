/// Backend'in gönderdiği olay türleri (backend: `SseEventType`).
enum SseEventType {
  applicationAnalyzed('APPLICATION_ANALYZED'),
  applicationFailed('APPLICATION_FAILED'),
  batchProgress('BATCH_PROGRESS'),
  batchCompleted('BATCH_COMPLETED');

  const SseEventType(this.wireName);

  /// Akıştaki `event:` adı.
  final String wireName;

  /// Bilinmeyen olay adı için null (yeni backend sürümündeki olaylar eski uygulamayı bozmaz).
  static SseEventType? fromWire(String name) {
    for (final type in values) {
      if (type.wireName == name) return type;
    }
    return null;
  }
}

/// Uygulamaya iletilen olay: türü ve JSON içeriği.
///
/// Başvuru olaylarında `applicationId`, `jobId`, `jobTitle`, `status`, `aiMatchScore`, `errorMessage`;
/// toplu yükleme olaylarında `batchId`, `completed`, `failed`, `duplicate`, `total`, `status` alanları gelir.
class SseEvent {
  const SseEvent(this.type, this.payload);

  final SseEventType type;
  final Map<String, dynamic> payload;

  bool get isApplicationEvent =>
      type == SseEventType.applicationAnalyzed || type == SseEventType.applicationFailed;

  int? get applicationId => (payload['applicationId'] as num?)?.toInt();
  int? get jobId => (payload['jobId'] as num?)?.toInt();
  String? get jobTitle => payload['jobTitle'] as String?;
  int? get aiMatchScore => (payload['aiMatchScore'] as num?)?.toInt();
}
