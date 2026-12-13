/// Aday ekranlarının kullandığı backend DTO'ları (backend: `com.example.aihire.dto.response`).
/// Tarihler ISO-8601 metin olarak gelir ve yerel saate çevrilir.
library;

DateTime? _date(Object? value) => value is String ? DateTime.parse(value).toLocal() : null;

List<String> _strings(Object? value) => (value as List? ?? const []).map((item) => '$item').toList();

int? _int(Object? value) => (value as num?)?.toInt();

/// Sayfalı liste yanıtı (backend: `PageResponse`). `page` 0'dan başlar.
class PageResult<T> {
  const PageResult({required this.content, required this.page, required this.totalPages, required this.last});

  factory PageResult.fromJson(Map<String, dynamic> json, T Function(Map<String, dynamic>) item) => PageResult(
    content: (json['content'] as List).map((e) => item(e as Map<String, dynamic>)).toList(),
    page: _int(json['page']) ?? 0,
    totalPages: _int(json['totalPages']) ?? 1,
    last: json['last'] as bool? ?? true,
  );

  final List<T> content;
  final int page;
  final int totalPages;
  final bool last;
}

/// İş ilanı.
class Job {
  const Job({
    required this.id,
    required this.title,
    required this.companyName,
    required this.description,
    required this.requiredSkills,
    required this.minExperienceYears,
    required this.active,
    this.createdAt,
  });

  factory Job.fromJson(Map<String, dynamic> json) => Job(
    id: _int(json['id'])!,
    title: json['title'] as String,
    companyName: json['companyName'] as String,
    description: json['description'] as String? ?? '',
    requiredSkills: _strings(json['requiredSkills']),
    minExperienceYears: _int(json['minExperienceYears']) ?? 0,
    active: json['active'] as bool? ?? true,
    createdAt: _date(json['createdAt']),
  );

  final int id;
  final String title;
  final String companyName;
  final String description;
  final List<String> requiredSkills;
  final int minExperienceYears;
  final bool active;
  final DateTime? createdAt;
}

/// Profil CV'sine göre önerilen ilan; [similarity] 0–1 arası kosinüs benzerliği.
class RecommendedJob {
  const RecommendedJob(this.job, this.similarity);

  factory RecommendedJob.fromJson(Map<String, dynamic> json) => RecommendedJob(
    Job.fromJson(json['job'] as Map<String, dynamic>),
    (json['similarity'] as num).toDouble(),
  );

  final Job job;
  final double similarity;

  /// Yüzde olarak benzerlik (0–100).
  int get percent => (similarity * 100).round().clamp(0, 100);
}

/// Başvuru durumu (backend: `ApplicationStatus`).
enum ApplicationStatus {
  processing('PROCESSING', 'Analiz ediliyor'),
  analyzed('ANALYZED', 'Değerlendirme bekliyor'),
  failed('FAILED', 'Analiz başarısız'),
  shortlisted('SHORTLISTED', 'Mülakata çağrıldı'),
  rejected('REJECTED', 'Reddedildi'),
  withdrawn('WITHDRAWN', 'Geri çekildi');

  const ApplicationStatus(this.json, this.label);

  final String json;

  /// Kullanıcıya gösterilen Türkçe ad.
  final String label;

  static ApplicationStatus fromJson(Object? value) =>
      values.firstWhere((status) => status.json == value, orElse: () => ApplicationStatus.processing);

  /// Backend `ApplicationStatusTransitions`: aday yalnızca karar verilmemiş başvuruyu geri çekebilir.
  bool get canWithdraw => this == processing || this == analyzed || this == failed;

  /// Backend `InterviewService.INTERVIEWABLE`: analizi bitmiş ve geri çekilmemiş başvurular.
  bool get isInterviewable => this == analyzed || this == shortlisted || this == rejected;
}

/// Başvuru listesi satırı.
class Application {
  const Application({
    required this.id,
    required this.jobId,
    required this.jobTitle,
    required this.companyName,
    required this.status,
    this.aiMatchScore,
    this.errorMessage,
    this.appliedAt,
    this.candidateFullName,
    this.source = ApplicationSource.selfApplied,
    this.suspiciousScore = false,
  });

  factory Application.fromJson(Map<String, dynamic> json) => Application(
    candidateFullName: json['candidateFullName'] as String?,
    source: ApplicationSource.fromJson(json['source']),
    suspiciousScore: json['suspiciousScore'] as bool? ?? false,
    id: _int(json['id'])!,
    jobId: _int(json['jobId'])!,
    jobTitle: json['jobTitle'] as String,
    companyName: json['companyName'] as String? ?? '',
    status: ApplicationStatus.fromJson(json['status']),
    aiMatchScore: _int(json['aiMatchScore']),
    errorMessage: json['errorMessage'] as String?,
    appliedAt: _date(json['appliedAt']),
  );

  final int id;
  final int jobId;
  final String jobTitle;
  final String companyName;
  final ApplicationStatus status;
  final int? aiMatchScore;
  final String? errorMessage;
  final DateTime? appliedAt;

  /// İK listesinde adayın adı (CV'den okunur; okunamazsa boş).
  final String? candidateFullName;
  final ApplicationSource source;

  /// Puan eşleşen yetkinliklerle orantısız yüksek: İK elle kontrol etmeli.
  final bool suspiciousScore;
}

/// Başvurunun kaynağı.
enum ApplicationSource {
  selfApplied('SELF_APPLIED', 'Kendisi başvurdu'),
  recruiterUpload('RECRUITER_UPLOAD', 'İK yükledi');

  const ApplicationSource(this.json, this.label);

  final String json;
  final String label;

  static ApplicationSource fromJson(Object? value) =>
      values.firstWhere((source) => source.json == value, orElse: () => ApplicationSource.selfApplied);
}

/// 4 haftalık kariyer planının bir haftası.
class RoadmapWeek {
  const RoadmapWeek({
    required this.weekNumber,
    required this.focusTopic,
    required this.actionableTask,
    required this.expectedOutcome,
  });

  factory RoadmapWeek.fromJson(Map<String, dynamic> json) => RoadmapWeek(
    weekNumber: _int(json['weekNumber']) ?? 0,
    focusTopic: json['focusTopic'] as String? ?? '',
    actionableTask: json['actionableTask'] as String? ?? '',
    expectedOutcome: json['expectedOutcome'] as String? ?? '',
  );

  final int weekNumber;
  final String focusTopic;
  final String actionableTask;
  final String expectedOutcome;
}

/// Başvuru detayı: analiz sonucu ve kariyer planı. Proje doğrulama soruları İK içindir; aday ekranında
/// gösterilmez (kullanıcı kararı, web ile aynı).
class ApplicationDetail {
  const ApplicationDetail({
    required this.id,
    required this.jobId,
    required this.jobTitle,
    required this.companyName,
    required this.status,
    this.aiMatchScore,
    this.aiScoreRationale,
    this.matchedSkills = const [],
    this.strengths = const [],
    this.missingSkills = const [],
    this.summary,
    this.roadmap = const [],
    this.errorMessage,
    this.analysisAttempts = 0,
    this.appliedAt,
    this.candidateFullName,
    this.candidateEmail,
    this.source = ApplicationSource.selfApplied,
    this.suspiciousScore = false,
    this.verificationQuestions = const [],
  });

  factory ApplicationDetail.fromJson(Map<String, dynamic> json) => ApplicationDetail(
    candidateFullName: json['candidateFullName'] as String?,
    candidateEmail: json['candidateEmail'] as String?,
    source: ApplicationSource.fromJson(json['source']),
    suspiciousScore: json['suspiciousScore'] as bool? ?? false,
    verificationQuestions: _strings(json['projectVerificationQuestions']),
    id: _int(json['id'])!,
    jobId: _int(json['jobId'])!,
    jobTitle: json['jobTitle'] as String,
    companyName: json['companyName'] as String? ?? '',
    status: ApplicationStatus.fromJson(json['status']),
    aiMatchScore: _int(json['aiMatchScore']),
    aiScoreRationale: json['aiScoreRationale'] as String?,
    matchedSkills: _strings(json['aiMatchedSkills']),
    strengths: _strings(json['aiStrengths']),
    missingSkills: _strings(json['aiMissingSkills']),
    summary: json['aiSummary'] as String?,
    roadmap: (json['careerRoadmap'] as List? ?? const [])
        .map((week) => RoadmapWeek.fromJson(week as Map<String, dynamic>))
        .toList(),
    errorMessage: json['errorMessage'] as String?,
    analysisAttempts: _int(json['analysisAttempts']) ?? 0,
    appliedAt: _date(json['appliedAt']),
  );

  final int id;
  final int jobId;
  final String jobTitle;
  final String companyName;
  final ApplicationStatus status;
  final int? aiMatchScore;
  final String? aiScoreRationale;
  final List<String> matchedSkills;
  final List<String> strengths;
  final List<String> missingSkills;
  final String? summary;
  final List<RoadmapWeek> roadmap;
  final String? errorMessage;
  final int analysisAttempts;
  final DateTime? appliedAt;
  final String? candidateFullName;
  final String? candidateEmail;
  final ApplicationSource source;
  final bool suspiciousScore;

  /// CV'deki projeleri doğrulamak için İK'ya önerilen sorular (yalnızca İK ekranında).
  final List<String> verificationQuestions;

  /// Backend `MAX_ANALYSIS_ATTEMPTS`: başarısız analiz en fazla 3 kez denenir.
  bool get canRetryAnalysis => status == ApplicationStatus.failed && analysisAttempts < 3;
}

/// Mülakat sorusunun zorluğu.
enum Difficulty {
  easy('EASY', 'Kolay'),
  medium('MEDIUM', 'Orta'),
  hard('HARD', 'Zor');

  const Difficulty(this.json, this.label);

  final String json;
  final String label;

  static Difficulty fromJson(Object? value) =>
      values.firstWhere((level) => level.json == value, orElse: () => Difficulty.medium);
}

/// Mülakat oturumunun durumu.
enum InterviewStatus {
  inProgress('IN_PROGRESS', 'Devam ediyor'),
  completed('COMPLETED', 'Tamamlandı'),
  expired('EXPIRED', 'Süresi doldu');

  const InterviewStatus(this.json, this.label);

  final String json;
  final String label;

  static InterviewStatus fromJson(Object? value) =>
      values.firstWhere((status) => status.json == value, orElse: () => InterviewStatus.inProgress);
}

/// Bir cevaba verilen geri bildirim.
class TurnFeedback {
  const TurnFeedback({this.correctPoints = const [], this.missedConcepts = const [], this.idealApproach});

  factory TurnFeedback.fromJson(Map<String, dynamic> json) => TurnFeedback(
    correctPoints: _strings(json['correctPoints']),
    missedConcepts: _strings(json['missedConcepts']),
    idealApproach: json['idealApproach'] as String?,
  );

  final List<String> correctPoints;
  final List<String> missedConcepts;
  final String? idealApproach;
}

/// Mülakatın bir turu: soru, cevap ve değerlendirme.
class InterviewTurn {
  const InterviewTurn({
    required this.turnNumber,
    required this.difficulty,
    required this.questionText,
    this.referencedCvProject,
    this.candidateAnswer,
    this.aiScore,
    this.feedback,
    this.askedAt,
  });

  factory InterviewTurn.fromJson(Map<String, dynamic> json) => InterviewTurn(
    turnNumber: _int(json['turnNumber'])!,
    difficulty: Difficulty.fromJson(json['difficulty']),
    questionText: json['questionText'] as String? ?? '',
    referencedCvProject: json['referencedCvProject'] as String?,
    candidateAnswer: json['candidateAnswer'] as String?,
    aiScore: _int(json['aiScore']),
    feedback: json['feedback'] is Map<String, dynamic>
        ? TurnFeedback.fromJson(json['feedback'] as Map<String, dynamic>)
        : null,
    askedAt: _date(json['askedAt']),
  );

  final int turnNumber;
  final Difficulty difficulty;
  final String questionText;
  final String? referencedCvProject;
  final String? candidateAnswer;
  final int? aiScore;
  final TurnFeedback? feedback;
  final DateTime? askedAt;

  bool get isAnswered => candidateAnswer != null;
}

/// Mülakat oturumu.
class InterviewSession {
  const InterviewSession({
    required this.id,
    required this.applicationId,
    required this.status,
    required this.currentDifficulty,
    required this.turns,
    this.overallScore,
    this.summaryFeedback,
    this.sharedWithRecruiter = false,
    this.startedAt,
    this.expiresAt,
  });

  factory InterviewSession.fromJson(Map<String, dynamic> json) => InterviewSession(
    id: _int(json['id'])!,
    applicationId: _int(json['applicationId'])!,
    status: InterviewStatus.fromJson(json['status']),
    currentDifficulty: Difficulty.fromJson(json['currentDifficulty']),
    turns: (json['turns'] as List? ?? const [])
        .map((turn) => InterviewTurn.fromJson(turn as Map<String, dynamic>))
        .toList(),
    overallScore: _int(json['overallScore']),
    summaryFeedback: json['summaryFeedback'] as String?,
    sharedWithRecruiter: json['sharedWithRecruiter'] as bool? ?? false,
    startedAt: _date(json['startedAt']),
    expiresAt: _date(json['expiresAt']),
  );

  /// Backend `InterviewSession.TOTAL_TURNS`.
  static const totalTurns = 5;

  /// Backend `app.interview.max-sessions-per-application`.
  static const maxSessionsPerApplication = 3;

  final int id;
  final int applicationId;
  final InterviewStatus status;
  final Difficulty currentDifficulty;
  final List<InterviewTurn> turns;
  final int? overallScore;
  final String? summaryFeedback;
  final bool sharedWithRecruiter;
  final DateTime? startedAt;
  final DateTime? expiresAt;

  /// Süresi dolmamış, devam eden oturum (süresi dolmuşu backend bir sonraki istekte kapatır).
  bool isActiveAt(DateTime now) =>
      status == InterviewStatus.inProgress && (expiresAt == null || expiresAt!.isAfter(now));

  /// Cevap bekleyen tur.
  InterviewTurn? get currentTurn =>
      status == InterviewStatus.inProgress ? turns.where((turn) => !turn.isAnswered).firstOrNull : null;

  InterviewSession copyWith({
    List<InterviewTurn>? turns,
    InterviewStatus? status,
    Difficulty? currentDifficulty,
    int? overallScore,
    bool? sharedWithRecruiter,
  }) => InterviewSession(
    id: id,
    applicationId: applicationId,
    status: status ?? this.status,
    currentDifficulty: currentDifficulty ?? this.currentDifficulty,
    turns: turns ?? this.turns,
    overallScore: overallScore ?? this.overallScore,
    summaryFeedback: summaryFeedback,
    sharedWithRecruiter: sharedWithRecruiter ?? this.sharedWithRecruiter,
    startedAt: startedAt,
    expiresAt: expiresAt,
  );
}

/// Cevap gönderme yanıtı. Son turda [nextTurn] boştur ve oturum tamamlanır.
class SubmitAnswerResult {
  const SubmitAnswerResult({
    required this.evaluatedTurn,
    required this.sessionStatus,
    this.nextTurn,
    this.nextDifficulty,
    this.overallScore,
  });

  factory SubmitAnswerResult.fromJson(Map<String, dynamic> json) => SubmitAnswerResult(
    evaluatedTurn: InterviewTurn.fromJson(json['evaluatedTurn'] as Map<String, dynamic>),
    nextTurn: json['nextTurn'] is Map<String, dynamic>
        ? InterviewTurn.fromJson(json['nextTurn'] as Map<String, dynamic>)
        : null,
    sessionStatus: InterviewStatus.fromJson(json['sessionStatus']),
    nextDifficulty: json['nextDifficulty'] == null ? null : Difficulty.fromJson(json['nextDifficulty']),
    overallScore: _int(json['overallScore']),
  );

  final InterviewTurn evaluatedTurn;
  final InterviewTurn? nextTurn;
  final InterviewStatus sessionStatus;
  final Difficulty? nextDifficulty;
  final int? overallScore;

  /// Yanıtı oturuma işler: değerlendirilen tur güncellenir, varsa sonraki soru eklenir. Böylece ekran yeni soruyu
  /// ek bir istek beklemeden gösterir.
  InterviewSession applyTo(InterviewSession session) {
    final turns = [
      for (final turn in session.turns) turn.turnNumber == evaluatedTurn.turnNumber ? evaluatedTurn : turn,
    ];
    final next = nextTurn;
    if (next != null && !turns.any((turn) => turn.turnNumber == next.turnNumber)) turns.add(next);
    return session.copyWith(
      turns: turns,
      status: sessionStatus,
      currentDifficulty: nextDifficulty,
      overallScore: overallScore,
    );
  }
}

// --- CV kontrolü ve ATS raporu (backend: CvCheckReport; hiçbir şey kaydedilmez) -----------------------------

/// Uyum puanının kategorisi; etiketler web (`labels.ts`) ile aynı.
enum ScoreCategory {
  technicalSkills('TECHNICAL_SKILLS', 'Teknik yetkinlik'),
  experience('EXPERIENCE', 'Deneyim'),
  education('EDUCATION', 'Eğitim'),
  projects('PROJECTS', 'Projeler');

  const ScoreCategory(this.json, this.label);

  final String json;
  final String label;

  static ScoreCategory fromJson(Object? value) =>
      values.firstWhere((category) => category.json == value, orElse: () => ScoreCategory.technicalSkills);
}

/// İlan şartının (veya anahtar kelimenin) önemi.
enum RequirementImportance {
  required('REQUIRED', 'Zorunlu'),
  preferred('PREFERRED', 'Tercih');

  const RequirementImportance(this.json, this.label);

  final String json;
  final String label;

  static RequirementImportance fromJson(Object? value) => values.firstWhere(
    (importance) => importance.json == value,
    orElse: () => RequirementImportance.preferred,
  );
}

/// İlan şartının CV'de karşılanma durumu. Renk tek başına anlam taşımaz; bu metin her zaman yazılır.
enum RequirementStatus {
  met('MET', 'Karşılanıyor'),
  partial('PARTIAL', 'Kısmen'),
  missing('MISSING', 'Eksik');

  const RequirementStatus(this.json, this.label);

  final String json;
  final String label;

  static RequirementStatus fromJson(Object? value) =>
      values.firstWhere((status) => status.json == value, orElse: () => RequirementStatus.missing);
}

/// İyileştirme önerisinin önceliği; değerler yüksekten düşüğe sıralıdır.
enum ImprovementPriority {
  high('HIGH', 'Yüksek'),
  medium('MEDIUM', 'Orta'),
  low('LOW', 'Düşük');

  const ImprovementPriority(this.json, this.label);

  final String json;
  final String label;

  static ImprovementPriority fromJson(Object? value) =>
      values.firstWhere((priority) => priority.json == value, orElse: () => ImprovementPriority.medium);
}

/// Uyum puanının bir kategorisi ve kısa yorumu.
class ScoreItem {
  const ScoreItem({required this.category, required this.score, required this.comment});

  factory ScoreItem.fromJson(Map<String, dynamic> json) => ScoreItem(
    category: ScoreCategory.fromJson(json['category']),
    score: _int(json['score']) ?? 0,
    comment: json['comment'] as String? ?? '',
  );

  final ScoreCategory category;
  final int score;
  final String comment;
}

/// İlanın tek bir şartı. [evidence] (CV'den alıntı) ve [note] boş olabilir.
class RequirementCheck {
  const RequirementCheck({
    required this.requirement,
    required this.importance,
    required this.status,
    this.evidence = '',
    this.note = '',
  });

  factory RequirementCheck.fromJson(Map<String, dynamic> json) => RequirementCheck(
    requirement: json['requirement'] as String? ?? '',
    importance: RequirementImportance.fromJson(json['importance']),
    status: RequirementStatus.fromJson(json['status']),
    evidence: json['evidence'] as String? ?? '',
    note: json['note'] as String? ?? '',
  );

  final String requirement;
  final RequirementImportance importance;
  final RequirementStatus status;
  final String evidence;
  final String note;
}

/// CV için iyileştirme önerisi. [before] boşsa CV'den alıntı yoktur; yalnızca [after] (öneri) gösterilir.
class Improvement {
  const Improvement({
    required this.priority,
    required this.title,
    this.detail = '',
    this.before = '',
    this.after = '',
  });

  factory Improvement.fromJson(Map<String, dynamic> json) => Improvement(
    priority: ImprovementPriority.fromJson(json['priority']),
    title: json['title'] as String? ?? '',
    detail: json['detail'] as String? ?? '',
    before: json['before'] as String? ?? '',
    after: json['after'] as String? ?? '',
  );

  final ImprovementPriority priority;
  final String title;
  final String detail;
  final String before;
  final String after;
}

/// İlan anahtar kelimesinin CV'de birebir bulunup bulunmadığı (sunucuda ölçülür).
class KeywordMatch {
  const KeywordMatch({required this.term, required this.importance, required this.found});

  factory KeywordMatch.fromJson(Map<String, dynamic> json) => KeywordMatch(
    term: json['term'] as String? ?? '',
    importance: RequirementImportance.fromJson(json['importance']),
    found: json['found'] as bool? ?? false,
  );

  final String term;
  final RequirementImportance importance;
  final bool found;
}

/// Tek bir ATS biçim kontrolü.
class AtsCheck {
  const AtsCheck({required this.key, required this.label, required this.passed, this.detail = ''});

  factory AtsCheck.fromJson(Map<String, dynamic> json) => AtsCheck(
    key: json['key'] as String? ?? '',
    label: json['label'] as String? ?? '',
    passed: json['passed'] as bool? ?? false,
    detail: json['detail'] as String? ?? '',
  );

  final String key;
  final String label;
  final bool passed;
  final String detail;
}

/// ATS'nin içerikle ilgili bulgusu ve çözüm önerisi.
class ContentIssue {
  const ContentIssue({required this.issue, this.suggestion = ''});

  factory ContentIssue.fromJson(Map<String, dynamic> json) =>
      ContentIssue(issue: json['issue'] as String? ?? '', suggestion: json['suggestion'] as String? ?? '');

  final String issue;
  final String suggestion;
}

List<T> _list<T>(Object? value, T Function(Map<String, dynamic>) item) =>
    (value as List? ?? const []).map((e) => item(e as Map<String, dynamic>)).toList();

/// ATS ölçümü: puan = %60 anahtar kelime kapsamı + %40 biçim kontrolleri (sunucuda hesaplanır).
class Ats {
  const Ats({
    required this.score,
    required this.keywordCoverage,
    this.keywords = const [],
    this.checks = const [],
    this.contentIssues = const [],
  });

  factory Ats.fromJson(Map<String, dynamic> json) => Ats(
    score: _int(json['score']) ?? 0,
    keywordCoverage: _int(json['keywordCoverage']) ?? 0,
    keywords: _list(json['keywords'], KeywordMatch.fromJson),
    checks: _list(json['checks'], AtsCheck.fromJson),
    contentIssues: _list(json['contentIssues'], ContentIssue.fromJson),
  );

  final int score;
  final int keywordCoverage;
  final List<KeywordMatch> keywords;
  final List<AtsCheck> checks;
  final List<ContentIssue> contentIssues;
}

/// Başvurmadan önce CV'nin ilana göre kontrolü: uyum değerlendirmesi ve ATS raporu (web ile aynı alan adları).
class CvCheckReport {
  const CvCheckReport({
    required this.verdict,
    required this.summary,
    required this.matchScore,
    required this.ats,
    this.scoreBreakdown = const [],
    this.requirements = const [],
    this.improvements = const [],
    this.interviewQuestions = const [],
  });

  factory CvCheckReport.fromJson(Map<String, dynamic> json) => CvCheckReport(
    verdict: json['verdict'] as String? ?? '',
    summary: json['summary'] as String? ?? '',
    matchScore: _int(json['matchScore']) ?? 0,
    scoreBreakdown: _list(json['scoreBreakdown'], ScoreItem.fromJson),
    requirements: _list(json['requirements'], RequirementCheck.fromJson),
    improvements: _list(json['improvements'], Improvement.fromJson),
    interviewQuestions: _strings(json['interviewQuestions']),
    ats: Ats.fromJson(json['ats'] as Map<String, dynamic>? ?? const {}),
  );

  final String verdict;
  final String summary;
  final int matchScore;
  final List<ScoreItem> scoreBreakdown;
  final List<RequirementCheck> requirements;
  final List<Improvement> improvements;
  final List<String> interviewQuestions;
  final Ats ats;
}
