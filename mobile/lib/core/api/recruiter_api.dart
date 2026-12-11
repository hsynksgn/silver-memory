import '../models/candidate_models.dart';
import '../models/recruiter_models.dart';
import 'api_client.dart';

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
