/**
 * TanStack Query anahtarları tek yerde tanımlanır: SSE olayı gelince hangi sorguların yenileneceği
 * (bkz. sse/invalidation.ts) bu anahtarlarla eşlenir, yazım hatası riski olmaz.
 * <p>
 * Anahtarlar hiyerarşiktir: bir öneki geçersiz kılmak altındakileri de yeniler. Örneğin bir ilanın başvuru
 * listesi, karşılaştırma matrisi ve istatistikleri `job(id)` altındadır.
 */
export const queryKeys = {
  me: ['me'] as const,
  applications: ['applications'] as const,
  application: (id: number) => ['applications', 'detail', id] as const,
  applicationInterviews: (id: number) => ['applications', 'detail', id, 'interviews'] as const,
  jobs: ['jobs'] as const,
  myJobsAll: ['jobs', 'mine'] as const,
  myJobs: (page: number) => ['jobs', 'mine', page] as const,
  job: (id: number) => ['jobs', 'detail', id] as const,
  /** İlanın başvuruya bağlı tüm görünümleri (liste, karşılaştırma) bu önekin altındadır. */
  jobApplications: (jobId: number) => ['jobs', 'detail', jobId, 'applications'] as const,
  jobApplicationList: (jobId: number, filters: object) =>
    ['jobs', 'detail', jobId, 'applications', 'list', filters] as const,
  jobComparison: (jobId: number) => ['jobs', 'detail', jobId, 'applications', 'compare'] as const,
  jobStats: (jobId: number) => ['jobs', 'detail', jobId, 'stats'] as const,
  talentPool: (jobId: number, limit: number) => ['jobs', 'detail', jobId, 'talent-pool', limit] as const,
  batch: (batchId: number) => ['batches', batchId] as const,
  // Aday paneli. Adayın başvuru listesi 'applications' altındadır: SSE analiz olayı hepsini yeniler.
  myApplicationsAll: ['applications', 'mine'] as const,
  myApplications: (page: number) => ['applications', 'mine', page] as const,
  publicJobs: (filters: object) => ['jobs', 'public', filters] as const,
  publicJob: (id: number) => ['jobs', 'public-detail', id] as const,
  recommendedJobs: ['jobs', 'recommended'] as const,
  interview: (sessionId: number) => ['interviews', sessionId] as const,
}
