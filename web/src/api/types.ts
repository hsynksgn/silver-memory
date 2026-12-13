/**
 * Backend DTO'larının TypeScript karşılıkları (backend: com.example.aihire.dto.*).
 * Tarihler JSON'da ISO-8601 metin olarak gelir; gerektiğinde `new Date(...)` ile çevrilir.
 */

export type UserRole = 'CANDIDATE' | 'RECRUITER'

export type ApplicationStatus =
  'PROCESSING' | 'ANALYZED' | 'FAILED' | 'SHORTLISTED' | 'REJECTED' | 'WITHDRAWN'

export type BatchStatus = 'PROCESSING' | 'COMPLETED' | 'COMPLETED_WITH_ERRORS'

/** Kullanıcının dışarıya gösterilen bilgileri (şifre hash'i vb. yok). */
export interface User {
  id: number
  fullName: string
  email: string
  role: UserRole
  title: string | null
  hasProfileCv: boolean
  talentPoolConsent: boolean
  createdAt: string
}

/** Kayıt ve giriş yanıtı. */
export interface AuthResponse {
  token: string
  tokenType: 'Bearer'
  expiresAt: string
  user: User
}

export interface LoginRequest {
  email: string
  password: string
}

export interface RegisterRequest {
  fullName: string
  email: string
  password: string
  role: UserRole
  title?: string
  kvkkConsent: boolean
  talentPoolConsent: boolean
}

/** Tüm hata yanıtlarının standart biçimi (backend: ErrorResponse). */
export interface ApiErrorBody {
  timestamp: string
  status: number
  error: string
  code: string
  message: string
  path: string
  fieldErrors: { field: string; message: string }[]
}

export interface SseTicketResponse {
  ticket: string
  expiresAt: string
}

/** APPLICATION_ANALYZED / APPLICATION_FAILED olayının içeriği. */
export interface ApplicationEventPayload {
  applicationId: number
  jobId: number
  jobTitle: string
  status: ApplicationStatus
  aiMatchScore: number | null
  errorMessage: string | null
}

/** BATCH_PROGRESS / BATCH_COMPLETED olayının içeriği. */
export interface BatchProgressPayload {
  batchId: number
  jobId: number
  completed: number
  failed: number
  duplicate: number
  total: number
  status: BatchStatus
}

/** SSE olayları: `type` alanı backend'deki SseEventType adıdır. */
export type SseEvent =
  | { type: 'APPLICATION_ANALYZED' | 'APPLICATION_FAILED'; payload: ApplicationEventPayload }
  | { type: 'BATCH_PROGRESS' | 'BATCH_COMPLETED'; payload: BatchProgressPayload }

// ---------------------------------------------------------------------------
// İlanlar, başvurular, toplu yükleme (Faz 5b)
// ---------------------------------------------------------------------------

export type ApplicationSource = 'SELF_APPLIED' | 'RECRUITER_UPLOAD'

export type BatchItemStatus = 'PENDING' | 'PROCESSED' | 'FAILED' | 'DUPLICATE'

export type InterviewStatus = 'IN_PROGRESS' | 'COMPLETED' | 'EXPIRED'

export type DifficultyLevel = 'EASY' | 'MEDIUM' | 'HARD'

/** Sayfalı liste yanıtı (backend: PageResponse). `page` 0'dan başlar. */
export interface Page<T> {
  content: T[]
  page: number
  size: number
  totalElements: number
  totalPages: number
  last: boolean
}

export interface Job {
  id: number
  title: string
  companyName: string
  description: string
  requiredSkills: string[]
  minExperienceYears: number
  active: boolean
  recruiterId: number
  createdAt: string
  updatedAt: string
  closedAt: string | null
}

/** İK'nın kendi ilanları listesinde: ilan + başvuru sayısı. */
export interface RecruiterJob {
  job: Job
  applicationCount: number
}

export interface JobInput {
  title: string
  companyName: string
  description: string
  requiredSkills: string[]
  minExperienceYears: number
}

export interface JobStats {
  jobId: number
  totalApplications: number
  countsByStatus: Partial<Record<ApplicationStatus, number>>
  averageScore: number | null
  /** Anahtar: "0-24", "25-49", "50-74", "75-100" */
  scoreDistribution: Record<string, number>
}

export interface Application {
  id: number
  jobId: number
  jobTitle: string
  companyName: string
  source: ApplicationSource
  candidateId: number | null
  candidateFullName: string | null
  status: ApplicationStatus
  aiMatchScore: number | null
  suspiciousScore: boolean
  errorMessage: string | null
  appliedAt: string
  analyzedAt: string | null
}

export interface RoadmapWeek {
  weekNumber: number
  focusTopic: string
  actionableTask: string
  expectedOutcome: string
}

export interface ApplicationDetail {
  id: number
  jobId: number
  jobTitle: string
  companyName: string
  source: ApplicationSource
  candidateId: number | null
  candidateFullName: string | null
  candidateEmail: string | null
  status: ApplicationStatus
  aiMatchScore: number | null
  aiScoreRationale: string | null
  aiMatchedSkills: string[] | null
  aiStrengths: string[] | null
  aiMissingSkills: string[] | null
  aiSummary: string | null
  careerRoadmap: RoadmapWeek[] | null
  projectVerificationQuestions: string[] | null
  suspiciousScore: boolean
  errorMessage: string | null
  analysisAttempts: number
  appliedAt: string
  analyzedAt: string | null
  decidedAt: string | null
}

export interface CandidateComparison {
  applicationId: number
  candidateFullName: string | null
  source: ApplicationSource
  status: ApplicationStatus
  aiMatchScore: number | null
  aiScoreRationale: string | null
  matchedSkills: string[] | null
  missingSkills: string[] | null
  strengths: string[] | null
  projectVerificationQuestions: string[] | null
  suspiciousScore: boolean
}

export interface TalentPoolCandidate {
  candidateId: number
  applicationId: number | null
  fullName: string
  title: string | null
  /** 0–1 arası kosinüs benzerliği */
  similarity: number
}

export interface BatchItem {
  itemId: number
  fileName: string
  itemStatus: BatchItemStatus
  applicationId: number | null
  candidateFullName: string | null
  status: ApplicationStatus | null
  aiMatchScore: number | null
  errorMessage: string | null
}

export interface Batch {
  batchId: number
  jobId: number
  totalFiles: number
  completedCount: number
  failedCount: number
  duplicateCount: number
  status: BatchStatus
  createdAt: string
  finishedAt: string | null
  items: BatchItem[]
}

export interface TurnFeedback {
  correctPoints: string[] | null
  missedConcepts: string[] | null
  idealApproach: string | null
}

export interface InterviewTurn {
  turnNumber: number
  difficulty: DifficultyLevel
  referencedCvProject: string | null
  questionText: string
  candidateAnswer: string | null
  aiScore: number | null
  feedback: TurnFeedback | null
  askedAt: string
  answeredAt: string | null
  timeSpentSeconds: number | null
}

export interface InterviewSession {
  id: number
  applicationId: number
  status: InterviewStatus
  currentDifficulty: DifficultyLevel
  currentTurn: number
  overallScore: number | null
  summaryFeedback: string | null
  sharedWithRecruiter: boolean
  startedAt: string
  completedAt: string | null
  expiresAt: string | null
  turns: InterviewTurn[]
}

// ---------------------------------------------------------------------------
// Aday paneli (Faz 5c)
// ---------------------------------------------------------------------------

/** Profil CV'sine göre önerilen ilan; `similarity` 0–1 arası kosinüs benzerliği. */
export interface RecommendedJob {
  job: Job
  similarity: number
}

/** Herkese açık ilan araması filtreleri (backend: JobSearchCriteria). */
export interface JobSearchFilters {
  title?: string
  company?: string
  skill?: string
  maxExperience?: number
  page: number
}

/** Cevap gönderme yanıtı. Son turda `nextTurn` boştur ve oturum COMPLETED olur. */
export interface SubmitAnswerResult {
  evaluatedTurn: InterviewTurn
  nextTurn: InterviewTurn | null
  sessionStatus: InterviewStatus
  nextDifficulty: DifficultyLevel | null
  overallScore: number | null
}

/** Hızlı dış ilan analizi sonucu; veritabanına başvuru kaydı yazılmaz. */
export interface QuickAnalysis {
  candidateName: string | null
  matchScore: number
  scoreRationale: string
  matchedSkills: string[] | null
  strengths: string[] | null
  missingSkills: string[] | null
  summary: string | null
  careerRoadmap: RoadmapWeek[] | null
  projectVerificationQuestions: string[] | null
}

// --- CV kontrolü ve ATS raporu (backend: CvCheckReport; hiçbir şey kaydedilmez) ---

export type ScoreCategory = 'TECHNICAL_SKILLS' | 'EXPERIENCE' | 'EDUCATION' | 'PROJECTS'
export type RequirementImportance = 'REQUIRED' | 'PREFERRED'
export type RequirementStatus = 'MET' | 'PARTIAL' | 'MISSING'
export type ImprovementPriority = 'HIGH' | 'MEDIUM' | 'LOW'

/** Uyum puanının kategori kırılımı (tam 4 kategori). */
export interface ScoreItem {
  category: ScoreCategory
  score: number
  comment: string
}

/** İlanın tek bir şartı ve CV'nin onu karşılama durumu. `evidence` ve `note` boş metin olabilir. */
export interface RequirementCheck {
  requirement: string
  importance: RequirementImportance
  status: RequirementStatus
  evidence: string
  note: string
}

/** CV için iyileştirme önerisi. `before` boşsa CV'den alıntı yoktur; yalnızca `after` (öneri) gösterilir. */
export interface Improvement {
  priority: ImprovementPriority
  title: string
  detail: string
  before: string
  after: string
}

export interface ContentIssue {
  issue: string
  suggestion: string
}

/** İlan anahtar kelimesinin CV'de birebir bulunup bulunmadığı (sunucuda ölçülür). */
export interface KeywordMatch {
  term: string
  importance: RequirementImportance
  found: boolean
}

/** Tek bir ATS biçim kontrolü. */
export interface AtsCheck {
  key: string
  label: string
  passed: boolean
  detail: string
}

/** ATS ölçümü: puan = %60 anahtar kelime kapsamı + %40 biçim kontrolleri. */
export interface Ats {
  score: number
  keywordCoverage: number
  keywords: KeywordMatch[]
  checks: AtsCheck[]
  contentIssues: ContentIssue[]
}

export interface CvCheckReport {
  verdict: string
  summary: string
  matchScore: number
  scoreBreakdown: ScoreItem[]
  requirements: RequirementCheck[]
  improvements: Improvement[]
  interviewQuestions: string[]
  ats: Ats
}
