import 'candidate_models.dart';

/// İK ekranlarının kullandığı backend DTO'ları (backend: `RecruiterJobResponse`, `JobStatsResponse`).

/// İK'nın kendi ilanı ve başvuru sayısı.
class RecruiterJob {
  const RecruiterJob(this.job, this.applicationCount);

  factory RecruiterJob.fromJson(Map<String, dynamic> json) => RecruiterJob(
    Job.fromJson(json['job'] as Map<String, dynamic>),
    (json['applicationCount'] as num?)?.toInt() ?? 0,
  );

  final Job job;
  final int applicationCount;
}

/// İlan istatistikleri.
class JobStats {
  const JobStats({
    required this.total,
    required this.countsByStatus,
    required this.scoreDistribution,
    this.averageScore,
  });

  factory JobStats.fromJson(Map<String, dynamic> json) {
    final counts = <ApplicationStatus, int>{};
    (json['countsByStatus'] as Map? ?? const {}).forEach((key, value) {
      counts[ApplicationStatus.fromJson(key)] = (value as num).toInt();
    });
    final distribution = {
      for (final bucket in scoreBuckets)
        bucket: ((json['scoreDistribution'] as Map?)?[bucket] as num?)?.toInt() ?? 0,
    };
    return JobStats(
      total: (json['totalApplications'] as num?)?.toInt() ?? 0,
      countsByStatus: counts,
      scoreDistribution: distribution,
      averageScore: (json['averageScore'] as num?)?.round(),
    );
  }

  /// Backend puan aralıkları (düşükten yükseğe).
  static const scoreBuckets = ['0-24', '25-49', '50-74', '75-100'];

  final int total;
  final Map<ApplicationStatus, int> countsByStatus;

  /// Aralık → başvuru sayısı; [scoreBuckets] sırasıyla.
  final Map<String, int> scoreDistribution;

  /// Analizi bitmiş başvuruların ortalama puanı (yuvarlanmış); hiç yoksa null.
  final int? averageScore;

  int count(ApplicationStatus status) => countsByStatus[status] ?? 0;
}

/// İK kararı.
enum Decision {
  shortlist(ApplicationStatus.shortlisted, 'Mülakata çağır'),
  reject(ApplicationStatus.rejected, 'Reddet');

  const Decision(this.status, this.label);

  final ApplicationStatus status;
  final String label;

  /// Backend durum makinesinin İK satırları: karar SHORTLISTED ↔ REJECTED arasında düzeltilebilir.
  static List<Decision> availableFor(ApplicationStatus status) => switch (status) {
    ApplicationStatus.analyzed => const [Decision.shortlist, Decision.reject],
    ApplicationStatus.shortlisted => const [Decision.reject],
    ApplicationStatus.rejected => const [Decision.shortlist],
    _ => const [],
  };
}

/// Yeni ilan veya ilan güncelleme isteği (backend: `CreateJobRequest`, `UpdateJobRequest`; ikisinin kuralları
/// aynıdır). Metinler gönderilmeden önce kırpılır.
class JobInput {
  const JobInput({
    required this.title,
    required this.companyName,
    required this.description,
    required this.requiredSkills,
    required this.minExperienceYears,
  });

  final String title;
  final String companyName;
  final String description;
  final List<String> requiredSkills;

  /// Alan boşsa veya tam sayı değilse null (doğrulama "girilmelidir" der).
  final int? minExperienceYears;

  Map<String, dynamic> toJson() => {
    'title': title.trim(),
    'companyName': companyName.trim(),
    'description': description.trim(),
    'requiredSkills': requiredSkills,
    'minExperienceYears': minExperienceYears,
  };
}

/// İndirilen CV: dosya adı backend'in `Content-Disposition` başlığından gelir.
class CvDownload {
  const CvDownload({required this.fileName, required this.bytes});

  final String fileName;
  final List<int> bytes;
}
