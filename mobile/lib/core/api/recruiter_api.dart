import 'package:dio/dio.dart';

import '../models/candidate_models.dart';
import '../models/recruiter_models.dart';
import 'api_client.dart';
import 'api_exception.dart';

/// İK uçları (backend: JobPostingController, ApplicationController, InterviewController).
/// Sahiplik backend'de denetlenir; başka İK'nın ilanı veya başvurusu 404 döner.
extension RecruiterApi on ApiClient {
  static const pageSize = 20;

  Map<String, dynamic> _map(dynamic data) => data as Map<String, dynamic>;

  Future<PageResult<RecruiterJob>> myJobs({int page = 0}) => send(
    (dio) =>
        dio.get('/jobs/mine', queryParameters: {'page': page, 'size': pageSize, 'sort': 'createdAt,desc'}),
    (data) => PageResult.fromJson(_map(data), RecruiterJob.fromJson),
  );

  Future<JobStats> jobStats(int jobId) =>
      send((dio) => dio.get('/jobs/$jobId/stats'), (data) => JobStats.fromJson(_map(data)));

  /// İlanı kapatır (`active=false`) veya yeniden yayına alır.
  Future<Job> setJobActive(int jobId, bool active) => send(
    (dio) => dio.patch('/jobs/$jobId/status', data: {'active': active}),
    (data) => Job.fromJson(_map(data)),
  );

  /// Yeni ilan; yayında olarak oluşturulur.
  Future<Job> createJob(JobInput input) =>
      send((dio) => dio.post('/jobs', data: input.toJson()), (data) => Job.fromJson(_map(data)));

  /// İlanı günceller (PUT: tüm alanlar yeniden gönderilir). Yeni başvurular güncel yetkinliklere göre puanlanır.
  Future<Job> updateJob(int jobId, JobInput input) =>
      send((dio) => dio.put('/jobs/$jobId', data: input.toJson()), (data) => Job.fromJson(_map(data)));

  /// Başvurunun orijinal CV PDF'i. Yalnızca kendi ilanındaki başvuru indirilebilir; başkasınınki 404 döner.
  /// Dosya adı backend'in `Content-Disposition` başlığından okunur, yoksa `cv-<id>.pdf`.
  Future<CvDownload> downloadCv(int applicationId) async {
    try {
      final response = await dio.get<List<int>>(
        '/applications/$applicationId/cv',
        options: Options(responseType: ResponseType.bytes),
      );
      return CvDownload(
        fileName:
            fileNameFromDisposition(response.headers.value('content-disposition')) ?? 'cv-$applicationId.pdf',
        bytes: response.data ?? const [],
      );
    } catch (error) {
      throw ApiException.from(error);
    }
  }

  /// İlanın başvuruları, yüksek puan önce. [status] verilirse yalnızca o durumdakiler.
  Future<PageResult<Application>> jobApplications(int jobId, {ApplicationStatus? status, int page = 0}) =>
      send(
        (dio) => dio.get(
          '/applications',
          queryParameters: {
            'jobId': jobId,
            'status': ?status?.json,
            'sort': 'aiMatchScore,desc',
            'page': page,
            'size': pageSize,
          },
        ),
        (data) => PageResult.fromJson(_map(data), Application.fromJson),
      );

  /// Mülakata çağırma veya reddetme.
  Future<Application> decide(int applicationId, Decision decision) => send(
    (dio) => dio.patch('/applications/$applicationId/status', data: {'status': decision.status.json}),
    (data) => Application.fromJson(_map(data)),
  );
}

/// `Content-Disposition` başlığındaki dosya adı. Türkçe karakterli ad RFC 5987 biçiminde (`filename*=UTF-8''...`)
/// gelir ve önceliklidir; yoksa düz `filename="..."` okunur. Yol ayırıcıları atılır (ad cihazda dosya adı olur).
String? fileNameFromDisposition(String? header) {
  if (header == null) return null;
  String? name;
  final encoded = RegExp(r"filename\*\s*=\s*UTF-8''([^;]+)", caseSensitive: false).firstMatch(header);
  if (encoded != null) {
    try {
      name = Uri.decodeComponent(encoded.group(1)!.trim());
    } catch (_) {
      // Bozuk yüzde kodlaması veya UTF-8: düz ada (ya da varsayılana) düşülür
      name = null;
    }
  }
  name ??= RegExp(r'filename\s*=\s*"?([^";]+)"?', caseSensitive: false).firstMatch(header)?.group(1)?.trim();
  final safe = name?.split(RegExp(r'[/\\]')).last.trim();
  return safe == null || safe.isEmpty ? null : safe;
}
