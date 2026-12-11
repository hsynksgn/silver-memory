import type {
  Application,
  ApplicationDetail,
  Batch,
  CandidateComparison,
  InterviewSession,
  Job,
  Page,
} from '../api/types'

/** İK testlerinde kullanılan örnek veriler. */

export function page<T>(content: T[]): Page<T> {
  return {
    content,
    page: 0,
    size: 20,
    totalElements: content.length,
    totalPages: content.length ? 1 : 0,
    last: true,
  }
}

export function testJob(overrides: Partial<Job> = {}): Job {
  return {
    id: 10,
    title: 'Backend Geliştirici',
    companyName: 'Örnek Yazılım',
    description: 'Ödeme sistemleri ekibine Java geliştirici arıyoruz.',
    requiredSkills: ['Java', 'Spring Boot', 'PostgreSQL', 'Kubernetes'],
    minExperienceYears: 3,
    active: true,
    recruiterId: 1,
    createdAt: '2026-12-01T10:00:00Z',
    updatedAt: '2026-12-01T10:00:00Z',
    closedAt: null,
    ...overrides,
  }
}

export function testApplication(overrides: Partial<Application> = {}): Application {
  return {
    id: 100,
    jobId: 10,
    jobTitle: 'Backend Geliştirici',
    companyName: 'Örnek Yazılım',
    source: 'RECRUITER_UPLOAD',
    candidateId: null,
    candidateFullName: 'Deniz Yıldız',
    status: 'ANALYZED',
    aiMatchScore: 86,
    suspiciousScore: false,
    errorMessage: null,
    appliedAt: '2026-12-02T10:00:00Z',
    analyzedAt: '2026-12-02T10:01:00Z',
    ...overrides,
  }
}

export function testDetail(overrides: Partial<ApplicationDetail> = {}): ApplicationDetail {
  return {
    id: 100,
    jobId: 10,
    jobTitle: 'Backend Geliştirici',
    companyName: 'Örnek Yazılım',
    source: 'SELF_APPLIED',
    candidateId: 5,
    candidateFullName: 'Deniz Yıldız',
    candidateEmail: 'deniz@example.com',
    status: 'ANALYZED',
    aiMatchScore: 86,
    aiScoreRationale: 'Java ve Spring Boot deneyimi güçlü.',
    aiMatchedSkills: ['Java', 'Spring Boot'],
    aiStrengths: ['Ödeme sistemleri deneyimi'],
    aiMissingSkills: ['Kubernetes'],
    aiSummary: '5 yıllık backend geliştirici.',
    careerRoadmap: [],
    projectVerificationQuestions: ['Ödeme projesinde hangi kilitleme yöntemini kullandınız?'],
    suspiciousScore: false,
    errorMessage: null,
    analysisAttempts: 1,
    appliedAt: '2026-12-02T10:00:00Z',
    analyzedAt: '2026-12-02T10:01:00Z',
    decidedAt: null,
    ...overrides,
  }
}

export function testComparison(overrides: Partial<CandidateComparison> = {}): CandidateComparison {
  return {
    applicationId: 100,
    candidateFullName: 'Deniz Yıldız',
    source: 'SELF_APPLIED',
    status: 'ANALYZED',
    aiMatchScore: 86,
    aiScoreRationale: 'Güçlü backend deneyimi.',
    matchedSkills: ['java', 'Spring  Boot', 'Docker'],
    missingSkills: ['Kubernetes'],
    strengths: ['Ödeme sistemleri'],
    projectVerificationQuestions: [],
    suspiciousScore: false,
    ...overrides,
  }
}

export function testBatch(overrides: Partial<Batch> = {}): Batch {
  return {
    batchId: 7,
    jobId: 10,
    totalFiles: 2,
    completedCount: 0,
    failedCount: 0,
    duplicateCount: 0,
    status: 'PROCESSING',
    createdAt: '2026-12-02T10:00:00Z',
    finishedAt: null,
    items: [
      {
        itemId: 1,
        fileName: 'deniz.pdf',
        itemStatus: 'PENDING',
        applicationId: null,
        candidateFullName: null,
        status: null,
        aiMatchScore: null,
        errorMessage: null,
      },
      {
        itemId: 2,
        fileName: 'ali.pdf',
        itemStatus: 'PENDING',
        applicationId: null,
        candidateFullName: null,
        status: null,
        aiMatchScore: null,
        errorMessage: null,
      },
    ],
    ...overrides,
  }
}

export function testInterview(overrides: Partial<InterviewSession> = {}): InterviewSession {
  return {
    id: 1,
    applicationId: 100,
    status: 'COMPLETED',
    currentDifficulty: 'HARD',
    currentTurn: 1,
    overallScore: 78,
    summaryFeedback: 'Eşzamanlılık konusunda güçlü.',
    sharedWithRecruiter: true,
    startedAt: '2026-12-03T10:00:00Z',
    completedAt: '2026-12-03T10:20:00Z',
    expiresAt: null,
    turns: [
      {
        turnNumber: 1,
        difficulty: 'MEDIUM',
        referencedCvProject: 'Ödeme sistemi',
        questionText: 'Çift ödemeyi nasıl engellersiniz?',
        candidateAnswer: 'İdempotency anahtarı kullanırım.',
        aiScore: 80,
        feedback: {
          correctPoints: ['İdempotency'],
          missedConcepts: ['Kilitleme'],
          idealApproach: 'Benzersiz anahtar.',
        },
        askedAt: '2026-12-03T10:00:00Z',
        answeredAt: '2026-12-03T10:05:00Z',
        timeSpentSeconds: 300,
      },
    ],
    ...overrides,
  }
}
