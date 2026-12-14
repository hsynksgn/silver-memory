import { readBlobError } from './blobError'
import { AI_TIMEOUT_MS, api } from './client'
import type {
  Application,
  ApplicationDetail,
  ApplicationSource,
  ApplicationStatus,
  Batch,
  CandidateComparison,
  InterviewSession,
  Job,
  JobInput,
  JobStats,
  Page,
  RecruiterJob,
  TalentPoolCandidate,
} from './types'

/**
 * İK paneli uçları (backend: JobPostingController, ApplicationController, BatchUploadController, InterviewController).
 * Sahiplik backend'de denetlenir; başkasının kaydı 404 döner.
 */

export const PAGE_SIZE = 20

export async function fetchMyJobs(page: number): Promise<Page<RecruiterJob>> {
  const { data } = await api.get<Page<RecruiterJob>>('/jobs/mine', {
    params: { page, size: PAGE_SIZE, sort: 'createdAt,desc' },
  })
  return data
}

export async function fetchJob(id: number): Promise<Job> {
  const { data } = await api.get<Job>(`/jobs/${id}`)
  return data
}

export async function createJob(input: JobInput): Promise<Job> {
  const { data } = await api.post<Job>('/jobs', input)
  return data
}

export async function updateJob(id: number, input: JobInput): Promise<Job> {
  const { data } = await api.put<Job>(`/jobs/${id}`, input)
  return data
}

/** İlanı kapatır (active=false) veya yeniden yayına alır. */
export async function setJobActive(id: number, active: boolean): Promise<Job> {
  const { data } = await api.patch<Job>(`/jobs/${id}/status`, { active })
  return data
}

export async function fetchJobStats(id: number): Promise<JobStats> {
  const { data } = await api.get<JobStats>(`/jobs/${id}/stats`)
  return data
}

export interface ApplicationFilters {
  status?: ApplicationStatus
  source?: ApplicationSource
  minScore?: number
  /** Backend izin listesi: aiMatchScore, appliedAt, candidateFullName, status ... */
  sort: 'aiMatchScore,desc' | 'appliedAt,desc' | 'candidateFullName,asc'
  page: number
}

export async function fetchJobApplications(
  jobId: number,
  filters: ApplicationFilters,
): Promise<Page<Application>> {
  const { data } = await api.get<Page<Application>>('/applications', {
    params: { jobId, ...filters, size: PAGE_SIZE },
  })
  return data
}

export async function fetchComparison(jobId: number): Promise<CandidateComparison[]> {
  const { data } = await api.get<CandidateComparison[]>('/applications/compare', { params: { jobId } })
  return data
}

export async function fetchApplication(id: number): Promise<ApplicationDetail> {
  const { data } = await api.get<ApplicationDetail>(`/applications/${id}`)
  return data
}

/** Mülakata çağırma (SHORTLISTED) veya reddetme (REJECTED); karar sonradan düzeltilebilir. */
export async function updateApplicationStatus(
  id: number,
  status: 'SHORTLISTED' | 'REJECTED',
): Promise<Application> {
  const { data } = await api.patch<Application>(`/applications/${id}/status`, { status })
  return data
}

/** Başarısız analizi yeniden başlatır (en fazla 3 deneme). */
export async function reanalyzeApplication(id: number): Promise<Application> {
  const { data } = await api.post<Application>(`/applications/${id}/reanalyze`)
  return data
}

/** CV dosyasını indirir. Dosya JWT gerektirdiği için düz bağlantı yerine Blob olarak alınır. */
export async function downloadCv(id: number): Promise<{ blob: Blob; fileName: string }> {
  const response = await api
    .get<Blob>(`/applications/${id}/cv`, { responseType: 'blob' })
    .catch(readBlobError)
  const disposition = String(response.headers['content-disposition'] ?? '')
  const match = /filename\*=UTF-8''([^;]+)|filename="?([^";]+)"?/i.exec(disposition)
  const fileName = match ? decodeURIComponent(match[1] ?? match[2]) : `cv-${id}.pdf`
  return { blob: response.data, fileName }
}

/** Toplu CV yükleme. `consentDeclared`: CV sahiplerinden rıza alındığı beyanı (zorunlu). */
export async function uploadBatch(jobId: number, files: File[], consentDeclared: boolean): Promise<Batch> {
  const form = new FormData()
  form.append('jobId', String(jobId))
  form.append('consentDeclared', String(consentDeclared))
  files.forEach((file) => form.append('files', file))
  // Çok dosyalı yükleme uzun sürebilir; genel 30 sn sınırı yerine 2 dk
  const { data } = await api.post<Batch>('/applications/batch-upload', form, { timeout: 120_000 })
  return data
}

export async function fetchBatch(batchId: number): Promise<Batch> {
  const { data } = await api.get<Batch>(`/batches/${batchId}`)
  return data
}

export async function fetchTalentPool(jobId: number, limit: number): Promise<TalentPoolCandidate[]> {
  // İlan metni yapay zekâyla vektöre çevrilip aranır (backend süre sınırı 120 sn); genel 30 sn yetmez
  const { data } = await api.get<TalentPoolCandidate[]>(`/jobs/${jobId}/matching-candidates`, {
    params: { limit },
    timeout: AI_TIMEOUT_MS,
  })
  return data
}

/** İK yalnızca adayın kendisiyle paylaştığı mülakat oturumlarını görür. */
export async function fetchApplicationInterviews(applicationId: number): Promise<InterviewSession[]> {
  const { data } = await api.get<InterviewSession[]>('/interviews', { params: { applicationId } })
  return data
}
