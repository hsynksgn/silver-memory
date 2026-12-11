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
