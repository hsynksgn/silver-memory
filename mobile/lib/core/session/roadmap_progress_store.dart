import 'dart:convert';

import 'key_value_store.dart';

/// Kariyer yol haritasında adayın "tamamladım" işaretlediği haftalar. Yalnızca cihazda tutulur: backend'de karşılığı
/// yok, plan adayın kendi takibi içindir. Anahtar kullanıcıya ve başvuruya özeldir (aynı cihazda başka hesap
/// başkasının ilerlemesini görmez).
class RoadmapProgressStore {
  RoadmapProgressStore(this._store);

  final KeyValueStore _store;

  String _key(int userId, int applicationId) => 'ai-hire.roadmap.$userId.$applicationId';

  /// Tamamlanan hafta numaraları; okunamazsa boş küme.
  Future<Set<int>> read(int userId, int applicationId) async {
    try {
      final raw = await _store.read(_key(userId, applicationId));
      if (raw == null) return {};
      return (jsonDecode(raw) as List).map((week) => (week as num).toInt()).toSet();
    } catch (_) {
      return {};
    }
  }

  Future<void> write(int userId, int applicationId, Set<int> weeks) =>
      _store.write(_key(userId, applicationId), jsonEncode(weeks.toList()..sort()));
}
