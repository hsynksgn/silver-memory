import type { ApplicationSource, ApplicationStatus, DifficultyLevel } from '../api/types'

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
