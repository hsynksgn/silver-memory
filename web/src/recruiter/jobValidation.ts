import type { JobInput } from '../api/types'
import type { FieldErrors } from '../auth/validation'

/** İlan formu kuralları: backend CreateJobRequest / UpdateJobRequest ile aynı. */
export const JOB_LIMITS = {
  title: 150,
  companyName: 100,
  description: 20_000,
  skills: 30,
  skill: 50,
  maxExperience: 40,
} as const

export function validateJob(values: JobInput): FieldErrors {
  const errors: FieldErrors = {}
  const title = values.title.trim()
  if (!title) errors.title = 'Pozisyon başlığı boş olamaz'
  else if (title.length > JOB_LIMITS.title) errors.title = 'Başlık en fazla 150 karakter olabilir'

  const company = values.companyName.trim()
  if (!company) errors.companyName = 'Şirket adı boş olamaz'
  else if (company.length > JOB_LIMITS.companyName)
    errors.companyName = 'Şirket adı en fazla 100 karakter olabilir'

  const description = values.description.trim()
  if (!description) errors.description = 'İlan açıklaması boş olamaz'
  else if (description.length > JOB_LIMITS.description)
    errors.description = 'Açıklama en fazla 20.000 karakter olabilir'

  if (values.requiredSkills.length === 0) errors.requiredSkills = 'En az bir yetkinlik girilmelidir'
  else if (values.requiredSkills.length > JOB_LIMITS.skills)
    errors.requiredSkills = 'En fazla 30 yetkinlik girilebilir'

  const years = values.minExperienceYears
  if (Number.isNaN(years)) errors.minExperienceYears = 'Minimum deneyim yılı girilmelidir'
  else if (!Number.isInteger(years)) errors.minExperienceYears = 'Deneyim yılı tam sayı olmalıdır'
  else if (years < 0) errors.minExperienceYears = 'Deneyim yılı negatif olamaz'
  else if (years > JOB_LIMITS.maxExperience) errors.minExperienceYears = 'Deneyim yılı en fazla 40 olabilir'
  return errors
}

/**
 * Yeni yetkinlikleri listeye ekler: virgülle ayrılmış birden çok değer kabul edilir, baştaki/sondaki boşluk atılır,
 * büyük/küçük harf farkı gözetmeden tekrarlar eklenmez. Çok uzun değer reddedilir (hata mesajı döner).
 */
export function addSkills(current: string[], raw: string): { skills: string[]; error?: string } {
  const skills = [...current]
  for (const part of raw.split(',')) {
    const skill = part.trim()
    if (!skill) continue
    if (skill.length > JOB_LIMITS.skill) return { skills, error: 'Yetkinlik en fazla 50 karakter olabilir' }
    if (skills.some((existing) => existing.toLocaleLowerCase('tr') === skill.toLocaleLowerCase('tr')))
      continue
    if (skills.length >= JOB_LIMITS.skills) return { skills, error: 'En fazla 30 yetkinlik girilebilir' }
    skills.push(skill)
  }
  return { skills }
}
