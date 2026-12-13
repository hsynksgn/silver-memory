import 'package:dio/dio.dart';

import 'fakes.dart';

/// Aday ekranı testleri için backend yanıtları ve basit yönlendirici.

/// "GET /jobs/1" gibi anahtarlarla sahte backend. Bir anahtarın değeri sabit yanıt veya isteğe göre yanıt üreten
/// fonksiyon olabilir. Tanımsız istek 404 döner (ekranın beklenmedik istek atması testte görünür olur).
class Routes {
  final Map<String, Object> _routes = {};

  void on(String key, Object reply) => _routes[key] = reply;

  FakeReply? handle(RequestOptions options) {
    final reply = _routes['${options.method} ${options.path}'];
    if (reply is FakeReply) return reply;
    if (reply is FakeReply Function(RequestOptions)) return reply(options);
    return FakeReply(404, errorBody(404, 'RESOURCE_NOT_FOUND', 'Kayıt bulunamadı.'));
  }
}

Map<String, dynamic> pageJson(List<Map<String, dynamic>> content, {int page = 0, bool last = true}) => {
  'content': content,
  'page': page,
  'size': 20,
  'totalElements': content.length,
  'totalPages': last ? page + 1 : page + 2,
  'last': last,
};

Map<String, dynamic> jobJson({
  int id = 1,
  String title = 'Java Geliştirici',
  bool active = true,
  List<String> skills = const ['Java', 'Spring Boot', 'PostgreSQL'],
}) => {
  'id': id,
  'title': title,
  'companyName': 'Mavi Yazılım',
  'description': 'Spring Boot ile REST servisleri geliştirecek ekip arkadaşı arıyoruz.',
  'requiredSkills': skills,
  'minExperienceYears': 2,
  'active': active,
  'recruiterId': 9,
  'createdAt': '2026-12-01T09:00:00Z',
  'updatedAt': '2026-12-01T09:00:00Z',
  'closedAt': null,
};

Map<String, dynamic> applicationJson({
  int id = 10,
  int jobId = 1,
  String status = 'ANALYZED',
  int? score = 78,
  String jobTitle = 'Java Geliştirici',
}) => {
  'id': id,
  'jobId': jobId,
  'jobTitle': jobTitle,
  'companyName': 'Mavi Yazılım',
  'source': 'SELF_APPLIED',
  'candidateId': 1,
  'candidateFullName': 'Ayşe Kara',
  'status': status,
  'aiMatchScore': score,
  'suspiciousScore': false,
  'errorMessage': status == 'FAILED' ? 'CV metni okunamadı.' : null,
  'appliedAt': '2026-12-05T09:00:00Z',
  'analyzedAt': null,
};

Map<String, dynamic> detailJson({
  int id = 10,
  String status = 'ANALYZED',
  int? score = 78,
  int attempts = 1,
}) => {
  ...applicationJson(id: id, status: status, score: score),
  'candidateEmail': 'ayse@example.com',
  'aiScoreRationale': score == null ? null : 'Java ve Spring deneyimin ilanla örtüşüyor.',
  'aiMatchedSkills': score == null ? null : ['Java', 'Spring Boot'],
  'aiStrengths': score == null ? null : ['Katmanlı mimari deneyimi'],
  'aiMissingSkills': score == null ? null : ['PostgreSQL'],
  'aiSummary': score == null ? null : 'Güçlü bir backend adayı.',
  'careerRoadmap': score == null
      ? null
      : [
          for (var week = 1; week <= 4; week++)
            {
              'weekNumber': week,
              'focusTopic': 'Konu $week',
              'actionableTask': 'Görev $week',
              'expectedOutcome': 'Çıktı $week',
            },
        ],
  'projectVerificationQuestions': ['İK sorusu'],
  'analysisAttempts': attempts,
  'decidedAt': null,
};

Map<String, dynamic> turnJson(int number, {String? answer, int? score}) => {
  'turnNumber': number,
  'difficulty': number == 1 ? 'MEDIUM' : 'HARD',
  'referencedCvProject': 'Kütüphane API',
  'questionText': '$number. soru: Bir REST servisinde işlem yönetimini nasıl yaparsın?',
  'candidateAnswer': answer,
  'aiScore': score,
  'feedback': score == null
      ? null
      : {
          'correctPoints': ['@Transactional sınırını doğru koydun'],
          'missedConcepts': ['İzolasyon seviyeleri'],
          'idealApproach': 'Servis katmanında işlem sınırı tanımlanır.',
        },
  'askedAt': DateTime.now().toUtc().toIso8601String(),
  'answeredAt': null,
  'timeSpentSeconds': null,
};

Map<String, dynamic> sessionJson({
  int id = 50,
  String status = 'IN_PROGRESS',
  List<Map<String, dynamic>>? turns,
  int? overall,
  bool shared = false,
}) => {
  'id': id,
  'applicationId': 10,
  'status': status,
  'currentDifficulty': 'MEDIUM',
  'currentTurn': 1,
  'overallScore': overall,
  'summaryFeedback': status == 'COMPLETED' ? 'Temel kavramlar sağlam.' : null,
  'sharedWithRecruiter': shared,
  'startedAt': '2026-12-10T09:00:00Z',
  'completedAt': null,
  'expiresAt': DateTime.now().toUtc().add(const Duration(minutes: 55)).toIso8601String(),
  'turns': turns ?? [turnJson(1)],
};

/// İK testleri: kendi ilanı + başvuru sayısı.
Map<String, dynamic> recruiterJobJson({
  int id = 1,
  bool active = true,
  int count = 3,
  String title = 'Java Geliştirici',
}) => {'job': jobJson(id: id, active: active, title: title), 'applicationCount': count};

/// İlan istatistikleri (backend her durumu 0 olsa da gönderir).
Map<String, dynamic> statsJson({double? average = 71.6}) => {
  'jobId': 1,
  'totalApplications': 5,
  'countsByStatus': {
    'PROCESSING': 1,
    'ANALYZED': 2,
    'FAILED': 0,
    'SHORTLISTED': 1,
    'REJECTED': 1,
    'WITHDRAWN': 0,
  },
  'averageScore': average,
  'scoreDistribution': {'0-24': 0, '25-49': 1, '50-74': 1, '75-100': 2},
};

/// CV kontrolü raporu (backend: `CvCheckReport`). [long]: dar ekran testi için uzun Türkçe şart ve öneri metinleri.
Map<String, dynamic> cvCheckJson({bool long = false}) {
  final longText = long
      ? ' — mikroservis mimarisinde dağıtık işlem yönetimi, gözlemlenebilirlik ve sürekli entegrasyon '
            'süreçlerinde uçtan uca sorumluluk almış olmak'
      : '';
  return {
    'verdict': 'Başvurmaya değer; iki eksiği kapatırsan güçlü bir aday olursun.',
    'summary': 'Java ve Spring deneyimin ilanla örtüşüyor, veritabanı tarafı zayıf.',
    'matchScore': 72,
    'scoreBreakdown': [
      {'category': 'TECHNICAL_SKILLS', 'score': 80, 'comment': 'Java ve Spring Boot güçlü.'},
      {'category': 'EXPERIENCE', 'score': 65, 'comment': 'İki yıllık deneyim şartı sınırda.'},
      {'category': 'EDUCATION', 'score': 90, 'comment': 'Bilgisayar mühendisliği.'},
      {'category': 'PROJECTS', 'score': 55, 'comment': 'Projelerde ölçülebilir sonuç yok.'},
    ],
    'requirements': [
      {
        'requirement': 'Spring Boot ile REST servisi geliştirme$longText',
        'importance': 'REQUIRED',
        'status': 'MET',
        'evidence': 'Spring Boot ile kütüphane API’si geliştirdim.',
        'note': '',
      },
      {
        'requirement': 'PostgreSQL deneyimi',
        'importance': 'REQUIRED',
        'status': 'MISSING',
        'evidence': '',
        'note': '',
      },
      {
        'requirement': 'Docker bilgisi',
        'importance': 'PREFERRED',
        'status': 'PARTIAL',
        'evidence': '',
        'note': 'Yalnızca bir projede adı geçiyor.',
      },
    ],
    'improvements': [
      {
        'priority': 'LOW',
        'title': 'Özet bölümü ekle',
        'detail': 'İşe alımcı ilk birkaç satıra bakar.',
        'before': '',
        'after': 'Spring Boot ile REST servisleri geliştiren backend geliştiricisi.',
      },
      {
        'priority': 'HIGH',
        'title': 'Proje sonuçlarını sayıyla yaz$longText',
        'detail': 'Ölçülebilir sonuç güven verir.',
        'before': 'Kütüphane API’si geliştirdim.',
        'after': 'Kütüphane API’sini geliştirdim; yanıt süresini [%X] kısalttım.$longText',
      },
    ],
    'interviewQuestions': ['Kütüphane API’sinde işlem yönetimini nasıl yaptın?'],
    'ats': {
      'score': 64,
      'keywordCoverage': 60,
      'keywords': [
        {'term': 'Spring Boot', 'importance': 'REQUIRED', 'found': true},
        {'term': 'PostgreSQL', 'importance': 'REQUIRED', 'found': false},
        {'term': 'Docker', 'importance': 'PREFERRED', 'found': true},
      ],
      'checks': [
        {'key': 'TEXT_LAYER', 'label': 'Metin okunabiliyor', 'passed': true, 'detail': 'PDF metin içeriyor.'},
        {
          'key': 'CONTACT',
          'label': 'İletişim bilgisi',
          'passed': false,
          'detail': 'CV’de e-posta adresi bulunamadı.$longText',
        },
      ],
      'contentIssues': [
        {'issue': 'Tarih biçimleri tutarsız', 'suggestion': 'Hepsini AA/YYYY yaz.'},
      ],
    },
  };
}
