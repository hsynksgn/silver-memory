import type {
  ApplicationSource,
  ApplicationStatus,
  DifficultyLevel,
  ImprovementPriority,
  RequirementImportance,
  RequirementStatus,
  ScoreCategory,
} from '../api/types'

/** Backend durum adlarının kullanıcıya gösterilen Türkçe karşılıkları. */
export const STATUS_LABEL: Record<ApplicationStatus, string> = {
  PROCESSING: 'Analiz ediliyor',
  ANALYZED: 'Değerlendirme bekliyor',
  FAILED: 'Analiz başarısız',
  SHORTLISTED: 'Mülakata çağrıldı',
  REJECTED: 'Reddedildi',
  WITHDRAWN: 'Geri çekildi',
}

export const SOURCE_LABEL: Record<ApplicationSource, string> = {
  SELF_APPLIED: 'Kendisi başvurdu',
  RECRUITER_UPLOAD: 'İK yükledi',
}

export const DIFFICULTY_LABEL: Record<DifficultyLevel, string> = {
  EASY: 'Kolay',
  MEDIUM: 'Orta',
  HARD: 'Zor',
}

export const SUSPICIOUS_HINT =
  'Puan, eşleşen yetkinliklerle orantısız yüksek. CV’yi elle kontrol etmeden karar verme.'

/** CV kontrolü raporu: uyum puanı kategorileri. */
export const SCORE_CATEGORY_LABEL: Record<ScoreCategory, string> = {
  TECHNICAL_SKILLS: 'Teknik yetkinlik',
  EXPERIENCE: 'Deneyim',
  EDUCATION: 'Eğitim',
  PROJECTS: 'Projeler',
}

/** İlan şartının CV'de karşılanma durumu (renk tek başına anlam taşımaz; bu metin her zaman yazılır). */
export const REQUIREMENT_STATUS_LABEL: Record<RequirementStatus, string> = {
  MET: 'Karşılanıyor',
  PARTIAL: 'Kısmen',
  MISSING: 'Eksik',
}

export const IMPORTANCE_LABEL: Record<RequirementImportance, string> = {
  REQUIRED: 'Zorunlu',
  PREFERRED: 'Tercih',
}

export const PRIORITY_LABEL: Record<ImprovementPriority, string> = {
  HIGH: 'Yüksek',
  MEDIUM: 'Orta',
  LOW: 'Düşük',
}
