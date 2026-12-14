import 'package:dio/dio.dart';

import '../models/candidate_models.dart';
import '../models/user.dart';
import 'api_client.dart';

/// Seçilen PDF dosyası. Baytlar bellekte tutulur: Android'de de web önizlemesinde de aynı yol çalışır
/// (backend sınırı dosya başına 5 MB olduğu için bellek sorun değildir).
class PdfFile {
  const PdfFile({required this.name, required this.bytes});

  final String name;
  final List<int> bytes;

  /// Backend `spring.servlet.multipart.max-file-size`.
  static const maxBytes = 5 * 1024 * 1024;

  /// Göndermeden önce yerel kontrol; sorun yoksa null. Backend yine de denetler.
  String? get problem {
    if (!name.toLowerCase().endsWith('.pdf')) return 'Yalnızca PDF dosyası yükleyebilirsin.';
    if (bytes.isEmpty) return 'Dosya boş görünüyor.';
    if (bytes.length > maxBytes) return 'Dosya 5 MB’tan büyük olamaz.';
    return null;
  }

  MultipartFile toMultipart() =>
      MultipartFile.fromBytes(bytes, filename: name, contentType: DioMediaType('application', 'pdf'));
}

/// Aday uçları (backend: JobPostingController, ApplicationController, InterviewController, UserController).
/// Sahiplik backend'de denetlenir; başkasının başvurusu veya oturumu 404 döner.
extension CandidateApi on ApiClient {
  /// Liste sayfalarının boyutu (web ile aynı).
  static const pageSize = 20;

  /// Yapay zekâya senkron giden istekler (mülakat sorusu/değerlendirmesi). Zincir: backend toplam süre sınırı
  /// `gemini.sync-deadline` (120 sn) < bu değer (150 sn) < Nginx (180 sn); kullanıcı Türkçe hata mesajını görür.
  static final _aiOptions = Options(receiveTimeout: const Duration(seconds: 150));

  /// Dosya yükleme: yavaş mobil bağlantıda gönderim uzun sürebilir.
  static final _uploadOptions = Options(
    sendTimeout: const Duration(seconds: 60),
    receiveTimeout: const Duration(seconds: 60),
  );

  /// CV kontrolü: dosya yüklenir, yanıt yapay zekâ değerlendirmesini bekler (Gemini zaman aşımı + yeniden deneme).
  static final _uploadAiOptions = Options(
    sendTimeout: const Duration(seconds: 60),
    receiveTimeout: const Duration(seconds: 150),
  );

  Map<String, dynamic> _map(dynamic data) => data as Map<String, dynamic>;

  // --- İlanlar ---------------------------------------------------------------

  /// Profil CV'sine en uygun aktif ilanlar. Profil CV'si yoksa 422 (UNPROCESSABLE).
  Future<List<RecommendedJob>> recommendedJobs() => send(
    (dio) => dio.get('/jobs/recommended'),
    (data) => (data as List).map((e) => RecommendedJob.fromJson(_map(e))).toList(),
  );

  /// Aktif ilan araması; [query] başlıkta aranır.
  Future<PageResult<Job>> searchJobs({String? query, int page = 0}) => send(
    (dio) => dio.get(
      '/jobs',
      queryParameters: {
        if (query != null && query.trim().isNotEmpty) 'title': query.trim(),
        'page': page,
        'size': pageSize,
        'sort': 'createdAt,desc',
      },
    ),
    (data) => PageResult.fromJson(_map(data), Job.fromJson),
  );

  /// Kapalı ilan (sahibi dışındakilere) 404 döner.
  Future<Job> job(int id) => send((dio) => dio.get('/jobs/$id'), (data) => Job.fromJson(_map(data)));

  // --- Başvurular ------------------------------------------------------------

  /// PDF CV ile başvuru. Yanıt hemen döner (PROCESSING); analiz sonucu canlı bildirimle gelir.
  Future<Application> apply(int jobId, PdfFile file) => send(
    (dio) => dio.post(
      '/applications/apply',
      data: FormData.fromMap({'jobId': '$jobId', 'file': file.toMultipart()}),
      options: _uploadOptions,
    ),
    (data) => Application.fromJson(_map(data)),
  );

  /// Başvurmadan önce PDF CV'yi ilana göre kontrol eder: uyum ve ATS raporu. Hiçbir şey kaydedilmez;
  /// ilan başvuruya kapalıysa 422.
  Future<CvCheckReport> checkCv(int jobId, PdfFile file) => send(
    (dio) => dio.post(
      '/applications/cv-check',
      data: FormData.fromMap({'jobId': '$jobId', 'file': file.toMultipart()}),
      options: _uploadAiOptions,
    ),
    (data) => CvCheckReport.fromJson(_map(data)),
  );

  Future<PageResult<Application>> myApplications({int page = 0, int size = pageSize}) => send(
    (dio) =>
        dio.get('/applications/my', queryParameters: {'page': page, 'size': size, 'sort': 'appliedAt,desc'}),
    (data) => PageResult.fromJson(_map(data), Application.fromJson),
  );

  /// Adayın bu ilana yaptığı başvuru (varsa). Aynı ilana ikinci kez başvurulamaz (geri çekilmiş olsa bile);
  /// ilan ekranı başvuru düğmesi yerine mevcut başvuruyu gösterir. En fazla 100 kayıt okunur (web ile aynı).
  Future<Application?> myApplicationForJob(int jobId) async {
    final page = await myApplications(size: 100);
    return page.content.where((application) => application.jobId == jobId).firstOrNull;
  }

  Future<ApplicationDetail> myApplication(int id) =>
      send((dio) => dio.get('/applications/$id'), (data) => ApplicationDetail.fromJson(_map(data)));

  /// Karar verilmemiş başvuruyu geri çeker. Geri alınamaz.
  Future<Application> withdraw(int id) =>
      send((dio) => dio.patch('/applications/$id/withdraw'), (data) => Application.fromJson(_map(data)));

  /// Başarısız analizi yeniden kuyruğa alır.
  Future<Application> retryAnalysis(int id) =>
      send((dio) => dio.post('/applications/$id/reanalyze'), (data) => Application.fromJson(_map(data)));

  // --- Mülakat ---------------------------------------------------------------

  Future<List<InterviewSession>> interviewsFor(int applicationId) => send(
    (dio) => dio.get('/interviews', queryParameters: {'applicationId': applicationId}),
    (data) => (data as List).map((e) => InterviewSession.fromJson(_map(e))).toList(),
  );

  Future<InterviewSession> startInterview(int applicationId) => send(
    (dio) => dio.post('/interviews/start/$applicationId', options: _aiOptions),
    (data) => InterviewSession.fromJson(_map(data)),
  );

  Future<InterviewSession> interview(int id) =>
      send((dio) => dio.get('/interviews/$id'), (data) => InterviewSession.fromJson(_map(data)));

  Future<SubmitAnswerResult> submitAnswer(
    int sessionId, {
    required int turnNumber,
    required String answer,
    required int timeSpentSeconds,
  }) => send(
    (dio) => dio.post(
      '/interviews/$sessionId/answer',
      data: {'turnNumber': turnNumber, 'answer': answer, 'timeSpentSeconds': timeSpentSeconds},
      options: _aiOptions,
    ),
    (data) => SubmitAnswerResult.fromJson(_map(data)),
  );

  /// Tamamlanmış raporu İK ile paylaşır veya paylaşımı kaldırır.
  Future<InterviewSession> shareInterview(int sessionId, bool shared) => send(
    (dio) => dio.patch('/interviews/$sessionId/share', data: {'shared': shared}),
    (data) => InterviewSession.fromJson(_map(data)),
  );

  // --- Profil ----------------------------------------------------------------

  /// Profil CV'si: ilan önerileri bu CV'ye göre hesaplanır. Backend yanıt vermeden önce CV'yi yapay zekâyla
  /// vektöre çevirdiği için yapay zekâ zaman aşımı kullanılır.
  Future<User> uploadProfileCv(PdfFile file) => send(
    (dio) => dio.post(
      '/users/me/cv',
      data: FormData.fromMap({'file': file.toMultipart()}),
      options: _uploadAiOptions,
    ),
    (data) => User.fromJson(_map(data)),
  );

  Future<User> updateTalentPoolConsent(bool consent) => send(
    (dio) => dio.patch('/users/me/consents', data: {'talentPoolConsent': consent}),
    (data) => User.fromJson(_map(data)),
  );
}
