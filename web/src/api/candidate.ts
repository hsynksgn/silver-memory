import { readBlobError } from './blobError'
import { api } from './client'
import type {
  Application,
  ApplicationDetail,
  CvCheckReport,
  InterviewSession,
  Job,
  JobSearchFilters,
  Page,
  QuickAnalysis,
  RecommendedJob,
  SubmitAnswerResult,
  User,
} from './types'

/**
 * Aday paneli uçları (backend: JobPostingController, ApplicationController, InterviewController, UserController).
 * Sahiplik backend'de denetlenir; başkasının başvurusu veya oturumu 404 döner.
 */

export const CANDIDATE_PAGE_SIZE = 20

/**
 * Yapay zekâya senkron giden istekler (mülakat sorusu/değerlendirmesi, hızlı analiz) genel 30 sn sınırını aşabilir:
 * backend Gemini okuma zaman aşımı 60 sn, üstüne yeniden deneme. Kullanıcı bekleme göstergesini görür.
 */
const AI_TIMEOUT_MS = 150_000

// --- İlanlar ---------------------------------------------------------------

export async function searchJobs(filters: JobSearchFilters): Promise<Page<Job>> {
  const { page, ...criteria } = filters
  const { data } = await api.get<Page<Job>>('/jobs', {
    params: { ...criteria, page, size: CANDIDATE_PAGE_SIZE, sort: 'createdAt,desc' },
  })
  return data
}

/** Kapalı ilan (sahibi dışındakilere) 404 döner. */
export async function fetchPublicJob(id: number): Promise<Job> {
  const { data } = await api.get<Job>(`/jobs/${id}`)
  return data
}

/** Profil CV'sine en uygun 5 aktif ilan. Profil CV'si yoksa 422. */
export async function fetchRecommendedJobs(): Promise<RecommendedJob[]> {
  const { data } = await api.get<RecommendedJob[]>('/jobs/recommended')
  return data
}

// --- Başvurular ------------------------------------------------------------

/** PDF CV ile başvuru. Yanıt hemen döner (PROCESSING); analiz sonucu SSE ile gelir. */
export async function applyToJob(jobId: number, file: File): Promise<Application> {
  const form = new FormData()
  form.append('jobId', String(jobId))
  form.append('file', file)
  const { data } = await api.post<Application>('/applications/apply', form, { timeout: 60_000 })
  return data
}

export async function fetchMyApplications(page: number): Promise<Page<Application>> {
  const { data } = await api.get<Page<Application>>('/applications/my', {
    params: { page, size: CANDIDATE_PAGE_SIZE, sort: 'appliedAt,desc' },
  })
  return data
}

/**
 * Adayın bir ilana yaptığı başvuru (varsa). Aynı ilana ikinci kez başvurulamaz (geri çekilmiş olsa bile);
 * ilan sayfası başvuru formu yerine mevcut başvuruya bağlantı gösterir. Liste en fazla 100 kayıt okur.
 */
export async function findMyApplicationForJob(jobId: number): Promise<Application | null> {
  const { data } = await api.get<Page<Application>>('/applications/my', {
    params: { page: 0, size: 100, sort: 'appliedAt,desc' },
  })
  return data.content.find((application) => application.jobId === jobId) ?? null
}

export async function fetchMyApplication(id: number): Promise<ApplicationDetail> {
  const { data } = await api.get<ApplicationDetail>(`/applications/${id}`)
  return data
}

/** Karar verilmemiş başvuruyu geri çeker (PROCESSING, ANALYZED, FAILED). Geri alınamaz. */
export async function withdrawApplication(id: number): Promise<Application> {
  const { data } = await api.patch<Application>(`/applications/${id}/withdraw`)
  return data
}

export async function retryAnalysis(id: number): Promise<Application> {
  const { data } = await api.post<Application>(`/applications/${id}/reanalyze`)
  return data
}

// --- Mülakat simülatörü ----------------------------------------------------

export async function fetchInterviewsForApplication(applicationId: number): Promise<InterviewSession[]> {
  const { data } = await api.get<InterviewSession[]>('/interviews', { params: { applicationId } })
  return data
}

export async function startInterview(applicationId: number): Promise<InterviewSession> {
  const { data } = await api.post<InterviewSession>(`/interviews/start/${applicationId}`, undefined, {
    timeout: AI_TIMEOUT_MS,
  })
  return data
}

export async function fetchInterview(sessionId: number): Promise<InterviewSession> {
  const { data } = await api.get<InterviewSession>(`/interviews/${sessionId}`)
  return data
}

export async function submitAnswer(
  sessionId: number,
  body: { turnNumber: number; answer: string; timeSpentSeconds: number },
): Promise<SubmitAnswerResult> {
  const { data } = await api.post<SubmitAnswerResult>(`/interviews/${sessionId}/answer`, body, {
    timeout: AI_TIMEOUT_MS,
  })
  return data
}

/** Tamamlanmış raporu İK ile paylaşır veya paylaşımı kaldırır. */
export async function shareInterview(sessionId: number, shared: boolean): Promise<InterviewSession> {
  const { data } = await api.patch<InterviewSession>(`/interviews/${sessionId}/share`, { shared })
  return data
}

// --- Hızlı analiz ----------------------------------------------------------

/** Dış ilan metni + PDF CV; senkron yanıt. Saatte 10 istek sınırı vardır (429). */
export async function quickAnalyze(jobText: string, file: File): Promise<QuickAnalysis> {
  const form = new FormData()
  form.append('jobText', jobText)
  form.append('file', file)
  const { data } = await api.post<QuickAnalysis>('/applications/quick-analyze', form, {
    timeout: AI_TIMEOUT_MS,
  })
  return data
}

// --- CV kontrolü -----------------------------------------------------------

/**
 * PDF CV'yi bir ilana (`jobId`) ya da yapıştırılan ilan metnine (`jobText`) göre kontrol eder; uyum + ATS raporu döner.
 * Hiçbir şey kaydedilmez ve başvuru sayılmaz. Saatte 10 istek sınırı vardır (429); kapalı ilan 422.
 */
export async function checkCv(
  target: { jobId: number } | { jobText: string },
  file: File,
): Promise<CvCheckReport> {
  const form = new FormData()
  if ('jobId' in target) form.append('jobId', String(target.jobId))
  else form.append('jobText', target.jobText)
  form.append('file', file)
  const { data } = await api.post<CvCheckReport>('/applications/cv-check', form, {
    timeout: AI_TIMEOUT_MS,
  })
  return data
}

// --- Profil ve veri hakları ------------------------------------------------

/** Profil CV'si: ilan önerileri bu CV'nin vektörüne göre hesaplanır. */
export async function uploadProfileCv(file: File): Promise<User> {
  const form = new FormData()
  form.append('file', file)
  const { data } = await api.post<User>('/users/me/cv', form, { timeout: 60_000 })
  return data
}

export async function updateTalentPoolConsent(talentPoolConsent: boolean): Promise<User> {
  const { data } = await api.patch<User>('/users/me/consents', { talentPoolConsent })
  return data
}

/** KVKK erişim hakkı: tüm veriler tek JSON dosyası olarak. */
export async function exportMyData(): Promise<Blob> {
  const { data } = await api.get<Blob>('/users/me/data-export', { responseType: 'blob' }).catch(readBlobError)
  return data
}

/** Hesap ve tüm kişisel veriler kalıcı olarak silinir. */
export async function deleteMyAccount(): Promise<void> {
  await api.delete('/users/me')
}
