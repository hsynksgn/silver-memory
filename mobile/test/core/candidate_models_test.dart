import 'package:ai_hire_mobile/core/api/candidate_api.dart';
import 'package:ai_hire_mobile/core/models/candidate_models.dart';
import 'package:ai_hire_mobile/core/session/key_value_store.dart';
import 'package:ai_hire_mobile/core/session/roadmap_progress_store.dart';
import 'package:flutter_test/flutter_test.dart';

import '../support/candidate_fixtures.dart';

/// Aday modellerinin backend ile aynı olması gereken kuralları.
void main() {
  test('geri çekme ve mülakat kuralları backend durum makinesiyle aynı', () {
    expect(ApplicationStatus.values.where((s) => s.canWithdraw), [
      ApplicationStatus.processing,
      ApplicationStatus.analyzed,
      ApplicationStatus.failed,
    ]);
    expect(ApplicationStatus.values.where((s) => s.isInterviewable), [
      ApplicationStatus.analyzed,
      ApplicationStatus.shortlisted,
      ApplicationStatus.rejected,
    ]);
    expect(ApplicationStatus.fromJson('SHORTLISTED').label, 'Mülakata çağrıldı');
  });

  test('başarısız analiz en fazla 3 denemeye kadar yeniden denenebilir', () {
    expect(
      ApplicationDetail.fromJson(detailJson(status: 'FAILED', score: null, attempts: 2)).canRetryAnalysis,
      isTrue,
    );
    expect(
      ApplicationDetail.fromJson(detailJson(status: 'FAILED', score: null, attempts: 3)).canRetryAnalysis,
      isFalse,
    );
    expect(ApplicationDetail.fromJson(detailJson()).canRetryAnalysis, isFalse);
  });

  test('başvuru detayı analiz alanlarını ve yol haritasını okur', () {
    final detail = ApplicationDetail.fromJson(detailJson());
    expect(detail.matchedSkills, ['Java', 'Spring Boot']);
    expect(detail.missingSkills, ['PostgreSQL']);
    expect(detail.roadmap.map((w) => w.weekNumber), [1, 2, 3, 4]);
  });

  test('cevap sonucu oturuma işlenir: tur güncellenir, sonraki soru eklenir', () {
    final session = InterviewSession.fromJson(sessionJson());
    final result = SubmitAnswerResult.fromJson({
      'evaluatedTurn': turnJson(1, answer: 'cevap', score: 60),
      'nextTurn': turnJson(2),
      'sessionStatus': 'IN_PROGRESS',
      'nextDifficulty': 'HARD',
      'overallScore': null,
    });

    final updated = result.applyTo(session);

    expect(updated.turns.map((t) => t.turnNumber), [1, 2]);
    expect(updated.turns.first.aiScore, 60);
    expect(updated.currentTurn?.turnNumber, 2);
    expect(updated.currentDifficulty, Difficulty.hard);
    // Aynı sonuç iki kez işlenirse tur çoğalmaz
    expect(result.applyTo(updated).turns, hasLength(2));
  });

  test('süresi geçmiş oturum aktif sayılmaz', () {
    final session = InterviewSession.fromJson(sessionJson());
    expect(session.isActiveAt(DateTime.now()), isTrue);
    expect(session.isActiveAt(DateTime.now().add(const Duration(hours: 2))), isFalse);
  });

  test('PDF dosyası gönderilmeden önce yerelde denetlenir', () {
    expect(const PdfFile(name: 'CV.PDF', bytes: [1]).problem, isNull);
    expect(const PdfFile(name: 'cv.docx', bytes: [1]).problem, isNotNull);
    expect(const PdfFile(name: 'cv.pdf', bytes: []).problem, 'Dosya boş görünüyor.');
    expect(PdfFile(name: 'cv.pdf', bytes: List.filled(PdfFile.maxBytes + 1, 0)).problem, contains('5 MB'));
  });

  test('yol haritası ilerlemesi kullanıcıya ve başvuruya özeldir', () async {
    final store = RoadmapProgressStore(MemoryKeyValueStore());
    await store.write(1, 10, {3, 1});

    expect(await store.read(1, 10), {1, 3});
    expect(await store.read(2, 10), isEmpty);
    expect(await store.read(1, 11), isEmpty);
  });
}
