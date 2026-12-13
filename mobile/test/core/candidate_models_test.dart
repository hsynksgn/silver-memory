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

  test('cvKontroluRaporuAyristirilir', () {
    final report = CvCheckReport.fromJson(cvCheckJson());

    expect(report.matchScore, 72);
    expect(report.verdict, startsWith('Başvurmaya değer'));
    expect(report.scoreBreakdown.map((item) => item.category), [
      ScoreCategory.technicalSkills,
      ScoreCategory.experience,
      ScoreCategory.education,
      ScoreCategory.projects,
    ]);
    expect(report.scoreBreakdown.first.category.label, 'Teknik yetkinlik');
    expect(report.requirements.map((item) => item.status), [
      RequirementStatus.met,
      RequirementStatus.missing,
      RequirementStatus.partial,
    ]);
    expect(report.requirements.last.importance, RequirementImportance.preferred);
    expect(report.requirements[1].evidence, isEmpty);
    expect(report.improvements.map((item) => item.priority), [
      ImprovementPriority.low,
      ImprovementPriority.high,
    ]);
    expect(report.improvements.first.before, isEmpty);
    expect(report.interviewQuestions, hasLength(1));
    expect(report.ats.score, 64);
    expect(report.ats.keywordCoverage, 60);
    expect(report.ats.keywords.where((keyword) => !keyword.found).single.term, 'PostgreSQL');
    expect(report.ats.keywords.first.importance, RequirementImportance.required);
    expect(report.ats.checks.map((check) => check.passed), [true, false]);
    expect(report.ats.contentIssues.single.suggestion, 'Hepsini AA/YYYY yaz.');
    expect(RequirementStatus.fromJson('PARTIAL').label, 'Kısmen');
    expect(ImprovementPriority.fromJson('MEDIUM').label, 'Orta');
  });

  test('CV kontrolü raporunda eksik listeler ve eksik ats boş sayılır', () {
    final report = CvCheckReport.fromJson({
      'verdict': 'Değerlendirme',
      'matchScore': 40,
      'scoreBreakdown': null,
      'requirements': [],
    });

    expect(report.summary, isEmpty);
    expect(report.scoreBreakdown, isEmpty);
    expect(report.requirements, isEmpty);
    expect(report.improvements, isEmpty);
    expect(report.interviewQuestions, isEmpty);
    expect(report.ats.score, 0);
    expect(report.ats.keywords, isEmpty);
    expect(report.ats.checks, isEmpty);
    expect(report.ats.contentIssues, isEmpty);
  });

  test('yol haritası ilerlemesi kullanıcıya ve başvuruya özeldir', () async {
    final store = RoadmapProgressStore(MemoryKeyValueStore());
    await store.write(1, 10, {3, 1});

    expect(await store.read(1, 10), {1, 3});
    expect(await store.read(2, 10), isEmpty);
    expect(await store.read(1, 11), isEmpty);
  });
}
